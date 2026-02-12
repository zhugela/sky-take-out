package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.ErrorCode;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.entity.Setmeal;
import com.sky.entity.SetmealDish;
import com.sky.exception.BaseException;
import com.sky.exception.DeletionNotAllowedException;
import com.sky.exception.SetmealEnableFailedException;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealDishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.result.PageResult;
import com.sky.service.SetmealService;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SetmealServiceImpl implements SetmealService {

    @Autowired
    private SetmealMapper setmealMapper;
    @Autowired
    private SetmealDishMapper setmealDishMapper;
    @Autowired
    private DishMapper dishMapper;

    /**
     * 新增套餐,并且保存菜品与套餐之间的关系
     *
     * @param setmealDTO
     */
    @Transactional
    public void save(SetmealDTO setmealDTO) {
        // 1. 校验套餐名称唯一性
        Setmeal existSetmeal = setmealMapper.getByName(setmealDTO.getName());
        if (existSetmeal != null) {
            log.warn("新增套餐失败，套餐名称已存在: {}", setmealDTO.getName());
            throw new BaseException(ErrorCode.SETMEAL_NAME_EXIST_ERROR, 
                    "套餐名称'" + setmealDTO.getName() + "'已存在");
        }
        
        // 2. 转换并插入套餐主表
        Setmeal setmeal = new Setmeal();
        BeanUtils.copyProperties(setmealDTO, setmeal);
        setmealMapper.insert(setmeal);
        
        // 3. 获取自增主键，设置关联数据
        Long setmealId = setmeal.getId();
        List<SetmealDish> setmealDishes = setmealDTO.getSetmealDishes();
        setmealDishes.forEach(setmealDish -> {
            setmealDish.setSetmealId(setmealId);
        });
        
        // 4. 批量插入关联表
        setmealDishMapper.insertBatch(setmealDishes);
        log.info("新增套餐成功, setmealId={}", setmealId);
    }

    /**
     * 分页查询套餐
     *
     * @param setmealPageQueryDTO
     * @return
     */
    public PageResult pageQuery(SetmealPageQueryDTO setmealPageQueryDTO) {
        PageHelper.startPage(setmealPageQueryDTO.getPage(), setmealPageQueryDTO.getPageSize());
        Page<Setmeal> page = setmealMapper.pageQuery(setmealPageQueryDTO);
        return new PageResult(page.getTotal(), page.getResult());
    }

    /**
     * 批量删除套餐
     *
     * @param ids
     */
    @Transactional
    public void deleteBatch(List<Long> ids) {
        // 1. 收集所有起售中的套餐名称
        List<String> onSaleNames = new ArrayList<>();
        List<Long> validIds = new ArrayList<>();  // 存在且可删除的ID
        
        for (Long id : ids) {
            Setmeal setmeal = setmealMapper.getById(id);
            if (setmeal == null) {
                log.warn("删除套餐时，套餐不存在, id={}", id);
                continue;  // 不存在的跳过
            }
            if (StatusConstant.ENABLE.equals(setmeal.getStatus())) {
                onSaleNames.add(setmeal.getName());
            } else {
                validIds.add(id);
            }
        }
        
        // 2. 如果有起售中的套餐，返回详细信息
        if (!onSaleNames.isEmpty()) {
            String names = String.join("、", onSaleNames);
            log.warn("批量删除套餐失败，以下套餐正在起售中: {}", names);
            throw new BaseException(ErrorCode.SETMEAL_ON_SALE_DELETE_ERROR, 
                    "以下套餐正在起售中，不能删除：" + names);
        }
        
        // 3. 执行删除
        for (Long setmealId : validIds) {
            setmealMapper.deleteById(setmealId);
            setmealDishMapper.deleteBySetmealId(setmealId);
        }
        log.info("批量删除套餐成功, ids={}", validIds);
    }

    /**
     * 根据id查询套餐和套餐菜品关系
     *
     * @param id
     * @return
     */
    public SetmealVO getByIdWithDish(Long id) {
        // 检查套餐是否存在
        Setmeal setmeal = setmealMapper.getById(id);
        if (setmeal == null) {
            log.warn("查询套餐失败，套餐不存在, id={}", id);
            throw new BaseException(ErrorCode.SETMEAL_NOT_FOUND_ERROR, "套餐不存在，ID: " + id);
        }
        
        List<SetmealDish> setmealDishes = setmealDishMapper.getBySetmealId(id);

        SetmealVO setmealVO = new SetmealVO();
        BeanUtils.copyProperties(setmeal, setmealVO);
        setmealVO.setSetmealDishes(setmealDishes);

        return setmealVO;
    }

    /**
     * 修改套餐
     *
     * @param setmealDTO
     */
    @Transactional
    public void update(SetmealDTO setmealDTO) {
        // 1. 检查套餐是否存在
        if (setmealDTO.getId() == null) {
            throw new BaseException(ErrorCode.PARAMS_ERROR, "套餐ID不能为空");
        }
        Setmeal oldSetmeal = setmealMapper.getById(setmealDTO.getId());
        if (oldSetmeal == null) {
            log.warn("修改套餐失败，套餐不存在, id={}", setmealDTO.getId());
            throw new BaseException(ErrorCode.SETMEAL_NOT_FOUND_ERROR, "套餐不存在，ID: " + setmealDTO.getId());
        }
        
        // 2. 校验套餐名称唯一性（排除自己）
        Setmeal existSetmeal = setmealMapper.getByName(setmealDTO.getName());
        if (existSetmeal != null && !existSetmeal.getId().equals(setmealDTO.getId())) {
            log.warn("修改套餐失败，套餐名称已存在: {}", setmealDTO.getName());
            throw new BaseException(ErrorCode.SETMEAL_NAME_EXIST_ERROR, 
                    "套餐名称'" + setmealDTO.getName() + "'已存在");
        }
        
        // 3. 更新套餐主表
        Setmeal setmeal = new Setmeal();
        BeanUtils.copyProperties(setmealDTO, setmeal);
        setmealMapper.update(setmeal);

        // 4. 删除原有关联，重新插入
        Long setmealId = setmealDTO.getId();
        setmealDishMapper.deleteBySetmealId(setmealId);

        List<SetmealDish> setmealDishes = setmealDTO.getSetmealDishes();
        setmealDishes.forEach(setmealDish -> {
            setmealDish.setSetmealId(setmealId);
        });
        setmealDishMapper.insertBatch(setmealDishes);
        log.info("修改套餐成功, setmealId={}", setmealId);
    }

    /**
     * 套餐起售、停售
     * @param status
     * @param id
     */
    public void startOrStop(Integer status, Long id) {
        // 1. 检查套餐是否存在
        Setmeal existSetmeal = setmealMapper.getById(id);
        if (existSetmeal == null) {
            log.warn("操作套餐状态失败，套餐不存在, id={}", id);
            throw new BaseException(ErrorCode.SETMEAL_NOT_FOUND_ERROR, "套餐不存在，ID: " + id);
        }
        
        // 2. 起售时校验套餐内菜品状态
        if (StatusConstant.ENABLE.equals(status)) {
            List<Dish> dishList = dishMapper.getBySetmealId(id);
            
            // 收集所有停售菜品的名称
            List<String> disabledDishNames = new ArrayList<>();
            if (dishList != null && !dishList.isEmpty()) {
                for (Dish dish : dishList) {
                    if (StatusConstant.DISABLE.equals(dish.getStatus())) {
                        disabledDishNames.add(dish.getName());
                    }
                }
            }
            
            // 如果有停售菜品，返回详细信息
            if (!disabledDishNames.isEmpty()) {
                String dishNames = String.join("、", disabledDishNames);
                log.warn("套餐起售失败，包含停售菜品: {}, setmealId={}", dishNames, id);
                throw new BaseException(ErrorCode.SETMEAL_HAS_DISABLED_DISH_ERROR, 
                        "套餐内包含停售菜品：" + dishNames + "，请先起售这些菜品");
            }
        }

        // 3. 更新状态
        Setmeal setmeal = Setmeal.builder()
                .id(id)
                .status(status)
                .build();
        setmealMapper.update(setmeal);
        log.info("套餐状态更新成功, setmealId={}, newStatus={}", id, status);
    }

    /**
     * 条件查询
     * @param setmeal
     * @return
     */
    public List<Setmeal> list(Setmeal setmeal) {
        List<Setmeal> list = setmealMapper.list(setmeal);
        return list;
    }

    /**
     * 根据id查询菜品选项
     * @param id
     * @return
     */
    public List<DishItemVO> getDishItemById(Long id) {
        return setmealMapper.getDishItemBySetmealId(id);
    }
}