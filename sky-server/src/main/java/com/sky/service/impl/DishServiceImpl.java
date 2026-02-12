package com.sky.service.impl;


import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.ErrorCode;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.DishDTO;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.entity.DishFlavor;
import com.sky.entity.Setmeal;
import com.sky.exception.BaseException;
import com.sky.exception.DeletionNotAllowedException;
import com.sky.mapper.DishFlavorMapper;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealDishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.result.PageResult;
import com.sky.service.DishService;
import com.sky.utils.AliOssUtil;
import com.sky.vo.DishVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class DishServiceImpl implements DishService {

    @Autowired
    private DishMapper dishMapper;
    @Autowired
    private DishFlavorMapper dishFlavorMapper;
    @Autowired
    private SetmealMapper setmealMapper;
    @Autowired
    private SetmealDishMapper setmealDishMapper;
    @Autowired
    private AliOssUtil aliOssUtil;  // 【改进点6】注入OSS工具类，用于删除旧图片
    
    /**
     * 新增菜品和对应的口味
     *
     * @param dishDTO
     */
    @Transactional
    public void saveWithFlavor(DishDTO dishDTO) {
        // 1. 校验菜品名称唯一性
        Dish existDish = dishMapper.getByName(dishDTO.getName());
        if (existDish != null) {
            log.warn("新增菜品失败，菜品名称已存在: {}", dishDTO.getName());
            throw new BaseException(ErrorCode.DISH_NAME_EXIST_ERROR, 
                    "菜品名称'" + dishDTO.getName() + "'已存在");
        }

        // 2. 转换并插入菜品主表
        Dish dish = new Dish();
        BeanUtils.copyProperties(dishDTO, dish);
        dishMapper.insert(dish);

        // 3. 获取insert语句生成的主键值
        Long dishId = dish.getId();

        // 4. 处理口味数据
        List<DishFlavor> flavors = dishDTO.getFlavors();
        if (flavors != null && flavors.size() > 0) {
            flavors.forEach(dishFlavor -> {
                dishFlavor.setDishId(dishId);
            });
            //向口味表插入n条数据
            dishFlavorMapper.insertBatch(flavors);
        }
        log.info("新增菜品成功, dishId={}", dishId);
    }

    /**
     * 菜品分页查询
     *
     * @param dishPageQueryDTO
     * @return
     */
    public PageResult pageQuery(DishPageQueryDTO dishPageQueryDTO) {
        PageHelper.startPage(dishPageQueryDTO.getPage(), dishPageQueryDTO.getPageSize());
        Page<DishVO> page = dishMapper.pageQuery(dishPageQueryDTO);
        return new PageResult(page.getTotal(), page.getResult());
    }


    /**
     * 菜品批量删除
     *
     * @param ids
     */
    @Transactional
    @Override
    public void deleteBatch(List<Long> ids) {
        // 1. 收集所有起售中的菜品名称
        List<String> onSaleNames = new ArrayList<>();
        List<Long> validIds = new ArrayList<>();  // 存在且可删除的ID
        
        for (Long id : ids) {
            Dish dish = dishMapper.getById(id);
            if (dish == null) {
                log.warn("删除菜品时，菜品不存在, id={}", id);
                throw new BaseException(ErrorCode.DISH_NOT_FOUND_ERROR, "菜品不存在，ID: " + id);
            }
            if (StatusConstant.ENABLE.equals(dish.getStatus())) {
                onSaleNames.add(dish.getName());
            } else {
                validIds.add(id);
            }
        }
        
        // 2. 如果有起售中的菜品，返回详细信息
        if (!onSaleNames.isEmpty()) {
            String names = String.join("、", onSaleNames);
            log.warn("批量删除菜品失败，以下菜品正在起售中: {}", names);
            throw new BaseException(ErrorCode.DISH_ON_SALE_DELETE_ERROR, 
                    "以下菜品正在起售中，不能删除：" + names);
        }

        // 3. 判断当前菜品是否被套餐关联
        List<Long> setmealIds = setmealDishMapper.getSetmealIdsByDishIds(ids);
        if (setmealIds != null && setmealIds.size() > 0) {
            // 查询关联的套餐名称
            List<String> setmealNames = new ArrayList<>();
            for (Long setmealId : setmealIds) {
                Setmeal setmeal = setmealMapper.getById(setmealId);
                if (setmeal != null) {
                    setmealNames.add(setmeal.getName());
                }
            }
            String names = String.join("、", setmealNames);
            log.warn("批量删除菜品失败，菜品被套餐关联: {}", names);
            throw new BaseException(ErrorCode.DISH_RELATED_BY_SETMEAL_ERROR, 
                    "以下菜品被套餐关联，不能删除。关联的套餐：" + names);
        }

        // 4. 执行删除
        for (Long id : ids) {
            dishMapper.deleteById(id);
            dishFlavorMapper.deleteByDishId(id);
        }
        log.info("批量删除菜品成功, ids={}", ids);
    }
    
    /**
     * 根据id查询菜品和对应的口味数据
     *
     * @param id
     * @return
     */
    public DishVO getByIdWithFlavor(Long id) {
        // 1. 检查菜品是否存在
        Dish dish = dishMapper.getById(id);
        if (dish == null) {
            log.warn("查询菜品失败，菜品不存在, id={}", id);
            throw new BaseException(ErrorCode.DISH_NOT_FOUND_ERROR, "菜品不存在，ID: " + id);
        }

        // 2. 根据菜品id查询口味数据
        List<DishFlavor> dishFlavors = dishFlavorMapper.getByDishId(id);

        // 3. 将查询到的数据封装到VO
        DishVO dishVO = new DishVO();
        BeanUtils.copyProperties(dish, dishVO);
        dishVO.setFlavors(dishFlavors);

        return dishVO;
    }
    
    /**
     * 根据id修改菜品基本信息和对应的口味信息
     *
     * @param dishDTO
     */
    @Transactional
    public void updateWithFlavor(DishDTO dishDTO) {
        // 1. 检查菜品是否存在
        if (dishDTO.getId() == null) {
            throw new BaseException(ErrorCode.PARAMS_ERROR, "菜品ID不能为空");
        }
        Dish oldDish = dishMapper.getById(dishDTO.getId());
        if (oldDish == null) {
            log.warn("修改菜品失败，菜品不存在, id={}", dishDTO.getId());
            throw new BaseException(ErrorCode.DISH_NOT_FOUND_ERROR, "菜品不存在，ID: " + dishDTO.getId());
        }
        
        // 2. 校验菜品名称唯一性（排除自己）
        Dish existDish = dishMapper.getByName(dishDTO.getName());
        if (existDish != null && !existDish.getId().equals(dishDTO.getId())) {
            log.warn("修改菜品失败，菜品名称已存在: {}", dishDTO.getName());
            throw new BaseException(ErrorCode.DISH_NAME_EXIST_ERROR, 
                    "菜品名称'" + dishDTO.getName() + "'已存在");
        }
        
        // 3.【改进点6】如果图片发生了变化，删除OSS上的旧图片
        String oldImageUrl = oldDish.getImage();
        String newImageUrl = dishDTO.getImage();
        if (oldImageUrl != null && !oldImageUrl.equals(newImageUrl)) {
            String objectName = aliOssUtil.extractObjectName(oldImageUrl);
            if (objectName != null) {
                aliOssUtil.delete(objectName);
                log.info("菜品图片已更新，旧图片已删除: {}", oldImageUrl);
            }
        }

        // 4. 更新菜品主表
        Dish dish = new Dish();
        BeanUtils.copyProperties(dishDTO, dish);
        dishMapper.update(dish);

        // 5. 删除原有的口味数据
        dishFlavorMapper.deleteByDishId(dishDTO.getId());

        // 6. 重新插入口味数据
        List<DishFlavor> flavors = dishDTO.getFlavors();
        if (flavors != null && flavors.size() > 0) {
            flavors.forEach(dishFlavor -> {
                dishFlavor.setDishId(dishDTO.getId());
            });
            dishFlavorMapper.insertBatch(flavors);
        }
        log.info("修改菜品成功, dishId={}", dishDTO.getId());
    }
    
    /**
     * 根据分类id查询菜品
     *
     * @param categoryId
     * @return
     */
    @Override
    public List<Dish> listByCategoryId(Long categoryId) {
        Dish dish = Dish.builder()
                .categoryId(categoryId)
                .status(StatusConstant.ENABLE)
                .build();
        return dishMapper.list(dish);
    }

    /**
     * 条件查询菜品和口味
     * @param dish
     * @return
     */
    public List<DishVO> listWithFlavor(Dish dish) {
        List<Dish> dishList = dishMapper.list(dish);
        List<DishVO> dishVOList = new ArrayList<>();

        for (Dish d : dishList) {
            // 1. 创建 DishVO 对象
            DishVO dishVO = new DishVO();

            // 2. 复制 Dish 的属性到 DishVO
            BeanUtils.copyProperties(d, dishVO);

            // 3. 查询当前菜品的口味
            List<DishFlavor> flavors = dishFlavorMapper.getByDishId(d.getId());

            // 4. 设置口味到 DishVO
            dishVO.setFlavors(flavors);

            // 5. 添加到结果列表
            dishVOList.add(dishVO);
        }

        return dishVOList;
    }
    
    /**
     * 菜品起售停售
     *
     * @param status
     * @param id
     * @return 包含操作结果信息的Map
     */
    @Transactional
    public Map<String, Object> startOrStop(Integer status, Long id) {
        // 1. 检查菜品是否存在
        Dish dish = dishMapper.getById(id);
        if (dish == null) {
            log.warn("操作菜品状态失败，菜品不存在, id={}", id);
            throw new BaseException(ErrorCode.DISH_NOT_FOUND_ERROR, "菜品不存在，ID: " + id);
        }
        
        // 2. 更新菜品状态
        dish.setStatus(status);
        dishMapper.update(dish);
        
        // 3. 准备返回结果
        Map<String, Object> result = new HashMap<>();
        result.put("dishName", dish.getName());
        result.put("newStatus", status);

        // 4. 停售时级联处理关联套餐
        if (StatusConstant.DISABLE.equals(status)) {
            List<Long> dishIds = Collections.singletonList(id);
            List<Long> setmealIds = setmealDishMapper.getSetmealIdsByDishIds(dishIds);
            
            if (setmealIds != null && !setmealIds.isEmpty()) {
                // 收集受影响的套餐名称
                List<String> setmealNames = new ArrayList<>();
                
                for (Long setmealId : setmealIds) {
                    Setmeal setmeal = setmealMapper.getById(setmealId);
                    if (setmeal != null && StatusConstant.ENABLE.equals(setmeal.getStatus())) {
                        // 只停售当前起售状态的套餐
                        setmealNames.add(setmeal.getName());
                        Setmeal updateSetmeal = Setmeal.builder()
                                .id(setmealId)
                                .status(StatusConstant.DISABLE)
                                .build();
                        setmealMapper.update(updateSetmeal);
                    }
                }
                
                // 返回受影响的套餐信息
                if (!setmealNames.isEmpty()) {
                    result.put("affectedSetmeals", setmealNames);
                    result.put("message", "菜品已停售，同时停售了关联套餐：" + String.join("、", setmealNames));
                    log.info("菜品停售级联停售套餐: dishId={}, affectedSetmeals={}", id, setmealNames);
                }
            }
        }
        
        log.info("菜品状态更新成功, dishId={}, newStatus={}", id, status);
        return result;
    }

}
