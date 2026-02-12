package com.sky.service.impl;

import com.sky.constant.StatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.ShoppingCartDTO;
import com.sky.entity.Dish;
import com.sky.entity.Setmeal;
import com.sky.entity.ShoppingCart;
import com.sky.exception.ShoppingCartBusinessException;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.service.ShoppingCartService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 购物车业务实现
 *
 * 【核心逻辑】
 * 1. addShoppingCart：先查再插/更新（"判断已有则加量，没有则新增"模式）
 * 2. subShoppingCart：数量减1，为0则删除（"减量到0则删"模式）
 * 3. showShoppingCart：按userId隔离查询
 * 4. cleanShoppingCart：按userId删除全部
 *
 * 【改进点总结】
 * - 参数互斥校验（dishId/setmealId只能传一个）
 * - 菜品/套餐状态校验（停售不能加）
 * - dishFlavor为null的SQL BUG修复
 * - 脏数据告警日志
 */
@Service
@Slf4j
public class ShoppingCartServiceImpl implements ShoppingCartService {

    @Autowired
    private ShoppingCartMapper shoppingCartMapper;
    @Autowired
    private DishMapper dishMapper;
    @Autowired
    private SetmealMapper setmealMapper;

    /**
     * 添加购物车
     *
     * 【流程】
     * 1. 参数校验：dishId和setmealId互斥
     * 2. 构建查询条件（userId + dishId/setmealId + dishFlavor）
     * 3. 查库判断是否已存在
     *    - 已存在 → number+1（updateNumberById）
     *    - 不存在 → 查菜品/套餐信息填充 → insert
     *
     * 【关键点】
     * - BeanUtils.copyProperties(DTO → Entity) 减少手动set
     * - BaseContext.getCurrentId() 获取当前用户ID，保证数据隔离
     * - 菜品/套餐状态校验：停售商品不允许添加
     * - dishFlavor区分：同一菜品不同口味是不同的购物车记录
     */
    public void addShoppingCart(ShoppingCartDTO shoppingCartDTO) {
        // 【改进点1】参数校验：dishId 和 setmealId 必须且只能传一个
        Long dishId = shoppingCartDTO.getDishId();
        Long setmealId = shoppingCartDTO.getSetmealId();
        if (dishId == null && setmealId == null) {
            throw new ShoppingCartBusinessException("请选择菜品或套餐");
        }
        if (dishId != null && setmealId != null) {
            throw new ShoppingCartBusinessException("不能同时选择菜品和套餐");
        }

        ShoppingCart shoppingCart = new ShoppingCart();
        BeanUtils.copyProperties(shoppingCartDTO, shoppingCart);
        // 只能查询自己的购物车数据
        shoppingCart.setUserId(BaseContext.getCurrentId());

        log.info("用户{}添加购物车，dishId={}, setmealId={}, flavor={}",
                BaseContext.getCurrentId(), dishId, setmealId, shoppingCartDTO.getDishFlavor());

        // 判断当前商品是否在购物车中（SQL中dishFlavor已修复null判断）
        List<ShoppingCart> shoppingCartList = shoppingCartMapper.list(shoppingCart);

        if (shoppingCartList != null && !shoppingCartList.isEmpty()) {
            // 如果已经存在，就更新数量，数量加1
            ShoppingCart existCart = shoppingCartList.get(0);
            existCart.setNumber(existCart.getNumber() + 1);
            shoppingCartMapper.updateNumberById(existCart);

            // 【改进点】如果有脏数据（size > 1），记录日志告警
            if (shoppingCartList.size() > 1) {
                log.warn("购物车数据异常：用户{}的同一商品存在{}条记录，dishId={}, setmealId={}, flavor={}",
                        BaseContext.getCurrentId(), shoppingCartList.size(),
                        dishId, setmealId, shoppingCartDTO.getDishFlavor());
            }
        } else {
            // 如果不存在，插入数据，数量就是1
            if (dishId != null) {
                // 添加到购物车的是菜品
                Dish dish = dishMapper.getById(dishId);
                // 【改进点2】菜品存在性校验
                if (dish == null) {
                    throw new ShoppingCartBusinessException("菜品不存在或已下架");
                }
                // 【改进点3】菜品停售状态校验
                if (StatusConstant.DISABLE.equals(dish.getStatus())) {
                    throw new ShoppingCartBusinessException("该菜品已停售");
                }
                shoppingCart.setName(dish.getName());
                shoppingCart.setImage(dish.getImage());
                shoppingCart.setAmount(dish.getPrice());
            } else {
                // 添加到购物车的是套餐
                Setmeal setmeal = setmealMapper.getById(setmealId);
                // 【改进点2】套餐存在性校验
                if (setmeal == null) {
                    throw new ShoppingCartBusinessException("套餐不存在或已下架");
                }
                // 【改进点3】套餐停售状态校验
                if (StatusConstant.DISABLE.equals(setmeal.getStatus())) {
                    throw new ShoppingCartBusinessException("该套餐已停售");
                }
                shoppingCart.setName(setmeal.getName());
                shoppingCart.setImage(setmeal.getImage());
                shoppingCart.setAmount(setmeal.getPrice());
            }
            shoppingCart.setNumber(1);
            shoppingCart.setCreateTime(LocalDateTime.now());
            shoppingCartMapper.insert(shoppingCart);
        }
    }

    /**
     * 查看购物车
     *
     * 【注意】使用Builder模式构建查询条件，只设userId
     */
    public List<ShoppingCart> showShoppingCart() {
        return shoppingCartMapper.list(ShoppingCart.
                builder().
                userId(BaseContext.getCurrentId()).
                build());
    }

    /**
     * 减少购物车中商品数量
     *
     * 【流程】
     * 1. 构建查询条件
     * 2. 查库找到对应商品
     * 3. number==1 → 删除记录；number>1 → 减1
     *
     * 【设计】不存在时静默返回，保证接口幂等性
     */
    public void subShoppingCart(ShoppingCartDTO shoppingCartDTO) {
        ShoppingCart shoppingCart = new ShoppingCart();
        BeanUtils.copyProperties(shoppingCartDTO, shoppingCart);
        shoppingCart.setUserId(BaseContext.getCurrentId());

        List<ShoppingCart> list = shoppingCartMapper.list(shoppingCart);
        if (list == null || list.isEmpty()) {
            return;  // 商品不在购物车中，直接返回（幂等）
        }

        ShoppingCart cart = list.get(0);
        if (cart.getNumber() == 1) {
            // 数量为1，直接删除该条记录
            shoppingCartMapper.deleteById(cart.getId());
            log.info("用户{}购物车商品已删除，cartId={}", BaseContext.getCurrentId(), cart.getId());
        } else {
            // 数量减1
            cart.setNumber(cart.getNumber() - 1);
            shoppingCartMapper.updateNumberById(cart);
        }
    }

    /**
     * 清空购物车商品
     *
     * 【注意】下单成功后在OrderServiceImpl中也会调用此逻辑（deleteByUserId）
     */
    public void cleanShoppingCart() {
        Long userId = BaseContext.getCurrentId();
        log.info("用户{}清空购物车", userId);
        shoppingCartMapper.deleteByUserId(userId);
    }
}
