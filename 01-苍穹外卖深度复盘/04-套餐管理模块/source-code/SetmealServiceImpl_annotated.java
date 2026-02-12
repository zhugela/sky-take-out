/**
 * 套餐管理 Service 实现类 - 带详细注释版本
 * 
 * 【核心职责】
 * 1. 套餐的增删改查业务逻辑
 * 2. 套餐与菜品关联的维护
 * 3. 套餐状态管理及校验
 * 4. 事务管理
 * 
 * 【技术亮点】
 * - @Transactional 事务管理
 * - 多表关联操作
 * - 业务规则校验
 */
package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.entity.Setmeal;
import com.sky.entity.SetmealDish;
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

import java.util.List;

@Service
@Slf4j
public class SetmealServiceImpl implements SetmealService {

    @Autowired
    private SetmealMapper setmealMapper;
    
    @Autowired
    private SetmealDishMapper setmealDishMapper;  // 套餐-菜品关联表
    
    @Autowired
    private DishMapper dishMapper;  // 菜品表，用于起售时校验

    /**
     * 新增套餐，并保存套餐与菜品的关联关系
     * 
     * 【核心流程】
     * 1. DTO -> Entity 转换
     * 2. 插入套餐主表（获取自增主键）
     * 3. 设置关联表的套餐ID
     * 4. 批量插入关联表
     * 
     * 【事务说明】
     * - @Transactional 保证原子性
     * - 主表插入成功但关联表失败时，整体回滚
     * 
     * 【技术细节】
     * - setmeal.getId() 能获取到自增ID是因为 MyBatis 配置了 useGeneratedKeys
     * - 批量插入比循环单条插入效率高很多
     * 
     * 【改进点】
     * - 应该校验 categoryId 是否存在
     * - 应该校验套餐名称是否重复
     * - 应该校验菜品列表中的菜品是否都存在
     */
    @Transactional
    public void save(SetmealDTO setmealDTO) {
        // 1. DTO -> Entity
        Setmeal setmeal = new Setmeal();
        BeanUtils.copyProperties(setmealDTO, setmeal);
        
        // 2. 插入套餐主表
        // 思考：为什么要先插主表？
        // 答：因为需要获取自增主键ID，用于设置关联表的 setmeal_id
        setmealMapper.insert(setmeal);  // @AutoFill 自动填充审计字段
        
        // 3. 获取自增主键，设置到关联数据中
        Long setmealId = setmeal.getId();  // MyBatis useGeneratedKeys
        List<SetmealDish> setmealDishes = setmealDTO.getSetmealDishes();
        
        // 4. 为每个关联数据设置套餐ID
        setmealDishes.forEach(setmealDish -> {
            setmealDish.setSetmealId(setmealId);
        });
        
        // 5. 批量插入关联表
        // 思考：为什么用批量插入而不是循环单条插入？
        // 答：批量插入只需要1次数据库交互，效率更高
        setmealDishMapper.insertBatch(setmealDishes);
    }

    /**
     * 分页查询套餐
     * 
     * 【实现原理】
     * 1. PageHelper.startPage() 开启分页
     * 2. 紧跟其后的第一条 SELECT 会自动加 LIMIT
     * 3. 返回 Page 对象，包含 total 和 result
     * 
     * 【PageHelper 原理】
     * - 基于 MyBatis 拦截器实现
     * - 使用 ThreadLocal 存储分页参数
     * - 自动改写 SQL 添加 LIMIT 和 COUNT
     */
    public PageResult pageQuery(SetmealPageQueryDTO setmealPageQueryDTO) {
        // 1. 开启分页（必须紧挨着查询语句）
        PageHelper.startPage(setmealPageQueryDTO.getPage(), setmealPageQueryDTO.getPageSize());
        
        // 2. 执行查询（PageHelper 会自动添加 LIMIT）
        Page<Setmeal> page = setmealMapper.pageQuery(setmealPageQueryDTO);
        
        // 3. 封装返回结果
        return new PageResult(page.getTotal(), page.getResult());
    }

    /**
     * 批量删除套餐
     * 
     * 【业务规则】
     * 1. 起售中的套餐不能删除（保护用户体验）
     * 2. 删除套餐时要同时删除关联数据（保证数据一致性）
     * 
     * 【执行顺序】
     * 1. 先校验所有套餐状态（快速失败）
     * 2. 再执行删除操作
     * 
     * 【改进点】
     * - 应该检查套餐是否存在
     * - 应该返回具体哪些套餐不能删除
     */
    @Transactional
    public void deleteBatch(List<Long> ids) {
        // 1. 校验阶段：检查是否有起售中的套餐
        // 思考：为什么要先全部校验，而不是边删边校验？
        // 答：快速失败原则，如果有不能删除的，直接报错，不做部分删除
        ids.forEach(id -> {
            Setmeal setmeal = setmealMapper.getById(id);
            if (StatusConstant.ENABLE == setmeal.getStatus()) {
                // 起售中的套餐不能删除
                throw new DeletionNotAllowedException(MessageConstant.SETMEAL_ON_SALE);
            }
        });

        // 2. 删除阶段：删除套餐和关联数据
        ids.forEach(setmealId -> {
            // 删除套餐主表数据
            setmealMapper.deleteById(setmealId);
            
            // 删除关联表数据
            // 思考：为什么要删除关联表数据？
            // 答：保证数据一致性，避免产生孤儿数据
            setmealDishMapper.deleteBySetmealId(setmealId);
        });
    }

    /**
     * 根据ID查询套餐（包含关联的菜品）
     * 
     * 【使用场景】
     * - 编辑套餐时，需要回显套餐信息和包含的菜品
     * 
     * 【返回数据】
     * - SetmealVO = Setmeal基本信息 + List<SetmealDish>关联菜品
     */
    public SetmealVO getByIdWithDish(Long id) {
        // 1. 查询套餐基本信息
        Setmeal setmeal = setmealMapper.getById(id);
        
        // 2. 查询套餐关联的菜品
        List<SetmealDish> setmealDishes = setmealDishMapper.getBySetmealId(id);

        // 3. 组装 VO
        SetmealVO setmealVO = new SetmealVO();
        BeanUtils.copyProperties(setmeal, setmealVO);
        setmealVO.setSetmealDishes(setmealDishes);

        return setmealVO;
    }

    /**
     * 修改套餐
     * 
     * 【更新策略】
     * 对于关联表，采用"先删后插"策略：
     * 1. 更新套餐主表
     * 2. 删除原有关联
     * 3. 插入新关联
     * 
     * 【为什么不用"比对更新"？】
     * - 逻辑复杂：需要比较新旧数据，判断增删改
     * - 性能差别不大：关联数据量通常不大
     * - "先删后插"简单直接，不容易出错
     * 
     * 【改进点】
     * - 应该校验套餐是否存在
     * - 应该校验套餐名称唯一性
     */
    @Transactional
    public void update(SetmealDTO setmealDTO) {
        // 1. 更新套餐主表
        Setmeal setmeal = new Setmeal();
        BeanUtils.copyProperties(setmealDTO, setmeal);
        setmealMapper.update(setmeal);  // @AutoFill 自动更新 updateTime, updateUser

        // 2. 获取套餐ID
        Long setmealId = setmealDTO.getId();

        // 3. 删除原有关联
        setmealDishMapper.deleteBySetmealId(setmealId);

        // 4. 设置新关联的套餐ID
        List<SetmealDish> setmealDishes = setmealDTO.getSetmealDishes();
        setmealDishes.forEach(setmealDish -> {
            setmealDish.setSetmealId(setmealId);
        });
        
        // 5. 批量插入新关联
        setmealDishMapper.insertBatch(setmealDishes);
    }

    /**
     * 套餐起售/停售
     * 
     * 【核心业务规则】
     * - 起售时：必须校验套餐内所有菜品都是起售状态
     * - 停售时：无需校验，直接停售
     * 
     * 【联动关系】
     * ┌─────────────────────────────────────────┐
     * │  菜品停售 → 自动停售包含该菜品的套餐      │
     * │  (在 DishServiceImpl.startOrStop 中实现) │
     * ├─────────────────────────────────────────┤
     * │  套餐起售 → 校验菜品必须全部起售          │
     * │  (在本方法中实现)                        │
     * └─────────────────────────────────────────┘
     * 
     * 【改进点】
     * - 应该检查套餐是否存在
     * - 应该返回具体哪些菜品是停售状态
     */
    public void startOrStop(Integer status, Long id) {
        // 起售时需要校验
        if (status == StatusConstant.ENABLE) {
            // 1. 查询套餐包含的所有菜品
            // SQL: SELECT d.* FROM dish d 
            //      LEFT JOIN setmeal_dish sd ON d.id = sd.dish_id 
            //      WHERE sd.setmeal_id = ?
            List<Dish> dishList = dishMapper.getBySetmealId(id);
            
            // 2. 遍历检查是否有停售菜品
            if (dishList != null && dishList.size() > 0) {
                dishList.forEach(dish -> {
                    if (StatusConstant.DISABLE == dish.getStatus()) {
                        // 有停售菜品，抛出业务异常
                        // 思考：为什么要抛异常而不是返回错误码？
                        // 答：异常会被全局异常处理器捕获，统一处理
                        throw new SetmealEnableFailedException(
                            MessageConstant.SETMEAL_ENABLE_FAILED);
                    }
                });
            }
        }

        // 3. 更新套餐状态
        Setmeal setmeal = Setmeal.builder()
                .id(id)
                .status(status)
                .build();
        setmealMapper.update(setmeal);
    }

    /**
     * 条件查询套餐列表（用户端）
     * 
     * 【使用场景】
     * - 用户端按分类查询套餐列表
     * - 只查询起售状态的套餐
     */
    public List<Setmeal> list(Setmeal setmeal) {
        List<Setmeal> list = setmealMapper.list(setmeal);
        return list;
    }

    /**
     * 根据套餐ID查询包含的菜品详情（用户端）
     * 
     * 【使用场景】
     * - 用户点击套餐，查看套餐包含的菜品
     * 
     * 【返回数据】
     * - DishItemVO: 菜品名称、份数、图片、描述
     */
    public List<DishItemVO> getDishItemById(Long id) {
        return setmealMapper.getDishItemBySetmealId(id);
    }
}


