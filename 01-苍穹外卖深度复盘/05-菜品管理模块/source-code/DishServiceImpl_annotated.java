package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.DishDTO;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.entity.DishFlavor;
import com.sky.entity.Setmeal;
import com.sky.exception.DeletionNotAllowedException;
import com.sky.mapper.DishFlavorMapper;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealDishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.result.PageResult;
import com.sky.service.DishService;
import com.sky.vo.DishVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 🍲 菜品服务实现类
 * 
 * 【核心职责】
 * - 菜品 CRUD 操作
 * - 菜品-口味 一对多关联管理
 * - 菜品-套餐 联动逻辑（停售级联）
 * 
 * 【关键设计】
 * 1. 一对多关联：菜品和口味是 1:N 关系
 * 2. 事务管理：涉及多表操作的方法使用 @Transactional
 * 3. 联动逻辑：菜品停售时级联停售包含该菜品的套餐
 */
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
    
    /**
     * ➕ 新增菜品和对应的口味
     * 
     * 【⚡ 事务要点】
     * @Transactional 保证以下操作的原子性：
     * 1. 插入菜品主表
     * 2. 批量插入口味表
     * 
     * 【业务流程】
     * 1. DTO → Entity 转换
     * 2. 插入菜品表（@AutoFill 自动填充审计字段）
     * 3. 获取自增主键ID（MyBatis useGeneratedKeys）
     * 4. 设置口味的 dishId
     * 5. 批量插入口味表
     * 
     * 【与套餐模块对比】
     * - 菜品-口味：一对多关系
     * - 套餐-菜品：多对多关系
     * - 都需要事务保证原子性
     * 
     * 【改进空间】
     * - 缺少菜品名称唯一性校验
     * - 缺少分类存在性校验
     */
    @Transactional
    public void saveWithFlavor(DishDTO dishDTO) {
        // 1. DTO → Entity
        Dish dish = new Dish();
        BeanUtils.copyProperties(dishDTO, dish);

        // 2. 插入菜品表（@AutoFill 自动填充 createTime/updateTime/createUser/updateUser）
        dishMapper.insert(dish);

        // 3. 获取 MyBatis 返回的自增主键
        Long dishId = dish.getId();

        // 4. 处理口味数据
        List<DishFlavor> flavors = dishDTO.getFlavors();
        if (flavors != null && flavors.size() > 0) {
            // 设置每个口味的菜品ID
            flavors.forEach(dishFlavor -> {
                dishFlavor.setDishId(dishId);
            });
            // 批量插入口味表
            dishFlavorMapper.insertBatch(flavors);
        }
    }

    /**
     * 📄 菜品分页查询
     * 
     * 【技术实现】
     * - 使用 PageHelper 分页插件
     * - 返回 DishVO（包含分类名称）
     * 
     * 【PageHelper 原理】
     * 1. startPage 设置分页参数到 ThreadLocal
     * 2. Mapper 执行查询时，自动拼接 LIMIT 子句
     * 3. 返回 Page 对象，包含 total 和 result
     */
    public PageResult pageQuery(DishPageQueryDTO dishPageQueryDTO) {
        // 设置分页参数
        PageHelper.startPage(dishPageQueryDTO.getPage(), dishPageQueryDTO.getPageSize());
        
        // 执行分页查询（SQL 已关联 category 表获取分类名称）
        Page<DishVO> page = dishMapper.pageQuery(dishPageQueryDTO);
        
        return new PageResult(page.getTotal(), page.getResult());
    }

    /**
     * 🗑️ 菜品批量删除
     * 
     * 【⚡ 删除校验规则（双重校验）】
     * 1. 起售中的菜品不能删除（保护用户体验）
     * 2. 被套餐关联的菜品不能删除（数据完整性）
     * 
     * 【业务流程】
     * 1. 校验起售状态
     * 2. 校验套餐关联
     * 3. 删除菜品表数据
     * 4. 删除口味表数据（级联删除）
     * 
     * 【与套餐模块对比】
     * - 套餐删除：只校验起售状态
     * - 菜品删除：校验起售状态 + 套餐关联
     * - 原因：菜品是套餐的基础，需要额外的关联校验
     * 
     * 【改进空间】
     * - 校验失败时只返回通用提示，不知道具体是哪个菜品
     * - dish 可能为 null，存在 NPE 风险
     */
    @Transactional
    @Override
    public void deleteBatch(List<Long> ids) {
        // 校验1：是否存在起售中的菜品
        for (Long id : ids) {
            Dish dish = dishMapper.getById(id);
            // ⚠️ 改进点：dish 可能为 null，应先判空
            if (dish.getStatus() == StatusConstant.ENABLE) {
                // 起售中的菜品不能删除
                throw new DeletionNotAllowedException(MessageConstant.DISH_ON_SALE);
            }
        }

        // 校验2：是否被套餐关联
        List<Long> setmealIds = setmealDishMapper.getSetmealIdsByDishIds(ids);
        if (setmealIds != null && setmealIds.size() > 0) {
            // 被套餐关联的菜品不能删除
            throw new DeletionNotAllowedException(MessageConstant.DISH_BE_RELATED_BY_SETMEAL);
        }

        // 通过所有校验，执行删除
        for (Long id : ids) {
            // 删除菜品
            dishMapper.deleteById(id);
            // 级联删除口味数据
            dishFlavorMapper.deleteByDishId(id);
        }
    }
    
    /**
     * 🔍 根据ID查询菜品（带口味数据）
     * 
     * 【使用场景】
     * - 编辑菜品时，需要回显菜品信息和口味列表
     * 
     * 【返回数据】
     * - DishVO = Dish基本信息 + List<DishFlavor>
     */
    public DishVO getByIdWithFlavor(Long id) {
        // 1. 查询菜品基本信息
        Dish dish = dishMapper.getById(id);

        // 2. 查询口味数据
        List<DishFlavor> dishFlavors = dishFlavorMapper.getByDishId(id);

        // 3. 组装 VO
        DishVO dishVO = new DishVO();
        BeanUtils.copyProperties(dish, dishVO);
        dishVO.setFlavors(dishFlavors);

        return dishVO;
    }
    
    /**
     * ✏️ 修改菜品基本信息和口味信息
     * 
     * 【业务流程】
     * 1. 更新菜品基本信息
     * 2. 删除原有口味数据
     * 3. 重新插入新的口味数据
     * 
     * 【为什么先删后插？】
     * - 口味数据可能增加、减少、修改
     * - 先删后插比逐条比对更简单
     * - 口味数据量通常很小，性能影响可忽略
     * 
     * 【改进空间】
     * - 缺少菜品存在性校验
     * - 缺少菜品名称唯一性校验（排除自己）
     */
    public void updateWithFlavor(DishDTO dishDTO) {
        // 1. 更新菜品基本信息
        Dish dish = new Dish();
        BeanUtils.copyProperties(dishDTO, dish);
        dishMapper.update(dish);

        // 2. 删除原有口味数据
        dishFlavorMapper.deleteByDishId(dishDTO.getId());

        // 3. 重新插入口味数据
        List<DishFlavor> flavors = dishDTO.getFlavors();
        if (flavors != null && flavors.size() > 0) {
            flavors.forEach(dishFlavor -> {
                dishFlavor.setDishId(dishDTO.getId());
            });
            dishFlavorMapper.insertBatch(flavors);
        }
    }
    
    /**
     * 📋 根据分类ID查询菜品列表
     * 
     * 【使用场景】
     * - 新增/修改套餐时，选择套餐包含的菜品
     * 
     * 【查询条件】
     * - categoryId：分类ID
     * - status = 1：只查询起售中的菜品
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
     * 📋 根据条件查询菜品列表（带口味数据）
     * 
     * 【与 listByCategoryId 的区别】
     * - listByCategoryId：只返回 Dish 列表
     * - listWithFlavor：返回 DishVO 列表（包含口味数据）
     * 
     * 【使用场景】
     * - 用户端展示菜品时，需要显示口味选项
     */
    public List<DishVO> listWithFlavor(Dish dish) {
        // 1. 查询菜品列表
        List<Dish> dishList = dishMapper.list(dish);
        List<DishVO> dishVOList = new ArrayList<>();

        for (Dish d : dishList) {
            // 2. 创建 VO 并复制属性
            DishVO dishVO = new DishVO();
            BeanUtils.copyProperties(d, dishVO);

            // 3. 查询并设置口味数据
            List<DishFlavor> flavors = dishFlavorMapper.getByDishId(d.getId());
            dishVO.setFlavors(flavors);

            dishVOList.add(dishVO);
        }

        return dishVOList;
    }
    
    /**
     * 🔄 菜品起售/停售
     * 
     * 【⚡ 核心联动逻辑 - 重要！】
     * 
     * 当菜品停售时，需要级联停售包含该菜品的所有套餐。
     * 
     * 【为什么要级联停售？】
     * - 用户看到的套餐必须是完整可售的
     * - 如果套餐内有停售菜品，用户下单后无法制作
     * - 这是保护用户体验的设计
     * 
     * 【联动关系图】
     * ┌─────────────────────────────────────────────────────┐
     * │  菜品停售 → 自动停售包含该菜品的所有套餐              │
     * │            （本方法实现）                            │
     * ├─────────────────────────────────────────────────────┤
     * │  套餐起售 → 校验套餐内所有菜品必须是起售状态          │
     * │            （SetmealServiceImpl.startOrStop）        │
     * └─────────────────────────────────────────────────────┘
     * 
     * 【业务流程】
     * 1. 更新菜品状态
     * 2. 如果是停售操作：
     *    a. 查询包含该菜品的所有套餐ID
     *    b. 批量停售这些套餐
     * 
     * 【改进空间】
     * - 缺少菜品存在性校验
     * - 停售时没有返回受影响的套餐信息，用户无感知
     * - status 参数没有校验
     */
    @Transactional
    public void startOrStop(Integer status, Long id) {
        // 1. 更新菜品状态
        Dish dish = Dish.builder()
                .id(id)
                .status(status)
                .build();
        dishMapper.update(dish);

        // 2. 如果是停售操作，需要级联停售套餐
        if (status == StatusConstant.DISABLE) {
            // 构造菜品ID列表
            List<Long> dishIds = new ArrayList<>();
            dishIds.add(id);
            
            // 查询包含该菜品的所有套餐ID
            // SQL: SELECT setmeal_id FROM setmeal_dish WHERE dish_id IN (?)
            List<Long> setmealIds = setmealDishMapper.getSetmealIdsByDishIds(dishIds);
            
            // 批量停售这些套餐
            if (setmealIds != null && setmealIds.size() > 0) {
                for (Long setmealId : setmealIds) {
                    Setmeal setmeal = Setmeal.builder()
                            .id(setmealId)
                            .status(StatusConstant.DISABLE)
                            .build();
                    setmealMapper.update(setmeal);
                }
            }
        }
    }

}



