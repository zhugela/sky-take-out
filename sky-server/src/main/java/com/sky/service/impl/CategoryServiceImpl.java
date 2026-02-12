package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.ErrorCode;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.CategoryDTO;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.exception.BaseException;
import com.sky.exception.DeletionNotAllowedException;
import com.sky.mapper.CategoryMapper;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.result.PageResult;
import com.sky.service.CategoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 分类业务层
 */
@Service
@Slf4j
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private DishMapper dishMapper;
    @Autowired
    private SetmealMapper setmealMapper;

    /**
     * 新增分类
     * @param categoryDTO
     */
    public void save(CategoryDTO categoryDTO) {
        // 校验分类名称唯一性
        Category existCategory = categoryMapper.getByName(categoryDTO.getName());
        if (existCategory != null) {
            log.warn("新增分类失败，分类名称已存在: {}", categoryDTO.getName());
            throw new BaseException(ErrorCode.CATEGORY_NAME_EXIST_ERROR, 
                    "分类名称'" + categoryDTO.getName() + "'已存在");
        }
        
        Category category = new Category();
        //属性拷贝
        BeanUtils.copyProperties(categoryDTO, category);

        //分类状态默认为禁用状态0
        category.setStatus(StatusConstant.DISABLE);

        //设置创建时间、修改时间、创建人、修改人
        category.setCreateTime(LocalDateTime.now());
        category.setUpdateTime(LocalDateTime.now());
        category.setCreateUser(BaseContext.getCurrentId());
        category.setUpdateUser(BaseContext.getCurrentId());

        categoryMapper.insert(category);
    }

    /**
     * 分页查询
     * @param categoryPageQueryDTO
     * @return
     */
    public PageResult pageQuery(CategoryPageQueryDTO categoryPageQueryDTO) {
        PageHelper.startPage(categoryPageQueryDTO.getPage(),categoryPageQueryDTO.getPageSize());
        //下一条sql进行分页，自动加入limit关键字分页
        Page<Category> page = categoryMapper.pageQuery(categoryPageQueryDTO);
        return new PageResult(page.getTotal(), page.getResult());
    }

    /**
     * 根据id删除分类
     * @param id
     */
    public void deleteById(Long id) {
        // 检查分类是否存在
        Category category = categoryMapper.getById(id);
        if (category == null) {
            log.warn("删除分类失败，分类不存在, categoryId={}", id);
            throw new BaseException(ErrorCode.CATEGORY_NOT_FOUND_ERROR, "分类不存在，ID: " + id);
        }
        
        //查询当前分类是否关联了菜品，如果关联了就抛出业务异常
        Integer count = dishMapper.countByCategoryId(id);
        if(count > 0){
            //当前分类下有菜品，不能删除
            throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_DISH);
        }

        //查询当前分类是否关联了套餐，如果关联了就抛出业务异常
        count = setmealMapper.countByCategoryId(id);
        if(count > 0){
            //当前分类下有菜品，不能删除
            throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_SETMEAL);
        }

        //删除分类数据
        categoryMapper.deleteById(id);
        log.info("删除分类成功, categoryId={}", id);
    }

    /**
     * 修改分类
     * @param categoryDTO
     */
    public void update(CategoryDTO categoryDTO) {
        // 检查分类是否存在
        if (categoryDTO.getId() == null) {
            throw new BaseException(ErrorCode.PARAMS_ERROR, "分类ID不能为空");
        }
        Category oldCategory = categoryMapper.getById(categoryDTO.getId());
        if (oldCategory == null) {
            log.warn("修改分类失败，分类不存在, categoryId={}", categoryDTO.getId());
            throw new BaseException(ErrorCode.CATEGORY_NOT_FOUND_ERROR, "分类不存在，ID: " + categoryDTO.getId());
        }
        
        // 校验分类名称唯一性（排除自己）
        Category existCategory = categoryMapper.getByName(categoryDTO.getName());
        if (existCategory != null && !existCategory.getId().equals(categoryDTO.getId())) {
            log.warn("修改分类失败，分类名称已存在: {}", categoryDTO.getName());
            throw new BaseException(ErrorCode.CATEGORY_NAME_EXIST_ERROR, 
                    "分类名称'" + categoryDTO.getName() + "'已存在");
        }
        
        Category category = new Category();
        BeanUtils.copyProperties(categoryDTO,category);

        //设置修改时间、修改人
        category.setUpdateTime(LocalDateTime.now());
        category.setUpdateUser(BaseContext.getCurrentId());

        categoryMapper.update(category);
        log.info("修改分类成功, categoryId={}", categoryDTO.getId());
    }

    /**
     * 启用、禁用分类
     * @param status
     * @param id
     */
    public void startOrStop(Integer status, Long id) {
        // 1. 首先检查分类是否存在（无论启用还是禁用都要检查）
        Category category = categoryMapper.getById(id);
        if (category == null) {
            log.warn("操作分类失败，分类不存在, categoryId={}", id);
            throw new BaseException(ErrorCode.CATEGORY_NOT_FOUND_ERROR, "分类不存在，ID: " + id);
        }
        
        // 2. 如果是禁用操作，需要额外检查该分类下是否有在售菜品或套餐
        if (StatusConstant.DISABLE.equals(status)) {
            // 检查该分类下是否有在售菜品
            Integer dishOnSaleCount = dishMapper.countOnSaleByCategoryId(id);
            log.info("分类ID={}下在售菜品数量: {}", id, dishOnSaleCount);
            if (dishOnSaleCount != null && dishOnSaleCount > 0) {
                log.warn("禁用分类失败，分类下有{}个在售菜品, categoryId={}", dishOnSaleCount, id);
                throw new BaseException(ErrorCode.CATEGORY_HAS_DISH_ON_SALE_ERROR, 
                        "该分类下有" + dishOnSaleCount + "个在售菜品，请先停售后再禁用分类");
            }
            
            // 检查该分类下是否有在售套餐
            Integer setmealOnSaleCount = setmealMapper.countOnSaleByCategoryId(id);
            log.info("分类ID={}下在售套餐数量: {}", id, setmealOnSaleCount);
            if (setmealOnSaleCount != null && setmealOnSaleCount > 0) {
                log.warn("禁用分类失败，分类下有{}个在售套餐, categoryId={}", setmealOnSaleCount, id);
                throw new BaseException(ErrorCode.CATEGORY_HAS_SETMEAL_ON_SALE_ERROR, 
                        "该分类下有" + setmealOnSaleCount + "个在售套餐，请先停售后再禁用分类");
            }
        }
        
        // 3. 执行状态更新
        Category categoryToUpdate = Category.builder()
                .id(id)
                .status(status)
                .updateTime(LocalDateTime.now())
                .updateUser(BaseContext.getCurrentId())
                .build();
        categoryMapper.update(categoryToUpdate);
        log.info("分类状态更新成功, categoryId={}, newStatus={}", id, status);
    }

    /**
     * 根据类型查询分类
     * @param type
     * @return
     */
    public List<Category> list(Integer type) {
        return categoryMapper.list(type);
    }
}
