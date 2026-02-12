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
     * @param shoppingCartDTO
     */
    public void addShoppingCart(ShoppingCartDTO shoppingCartDTO) {
        // 参数校验：dishId 和 setmealId 必须且只能传一个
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
        //只能查询自己的购物车数据
        shoppingCart.setUserId(BaseContext.getCurrentId());

        log.info("用户{}添加购物车，dishId={}, setmealId={}, flavor={}",
                BaseContext.getCurrentId(), dishId, setmealId, shoppingCartDTO.getDishFlavor());

        //判断当前商品是否在购物车中
        List<ShoppingCart> shoppingCartList = shoppingCartMapper.list(shoppingCart);

        if (shoppingCartList != null && !shoppingCartList.isEmpty()) {
            //如果已经存在，就更新数量，数量加1
            ShoppingCart existCart = shoppingCartList.get(0);
            existCart.setNumber(existCart.getNumber() + 1);
            shoppingCartMapper.updateNumberById(existCart);

            // 如果有脏数据（size > 1），记录日志告警
            if (shoppingCartList.size() > 1) {
                log.warn("购物车数据异常：用户{}的同一商品存在{}条记录，dishId={}, setmealId={}, flavor={}",
                        BaseContext.getCurrentId(), shoppingCartList.size(),
                        dishId, setmealId, shoppingCartDTO.getDishFlavor());
            }
        } else {
            //如果不存在，插入数据，数量就是1

            //判断当前添加到购物车的是菜品还是套餐
            if (dishId != null) {
                //添加到购物车的是菜品
                Dish dish = dishMapper.getById(dishId);
                if (dish == null) {
                    throw new ShoppingCartBusinessException("菜品不存在或已下架");
                }
                if (StatusConstant.DISABLE.equals(dish.getStatus())) {
                    throw new ShoppingCartBusinessException("该菜品已停售");
                }
                shoppingCart.setName(dish.getName());
                shoppingCart.setImage(dish.getImage());
                shoppingCart.setAmount(dish.getPrice());
            } else {
                //添加到购物车的是套餐
                Setmeal setmeal = setmealMapper.getById(setmealId);
                if (setmeal == null) {
                    throw new ShoppingCartBusinessException("套餐不存在或已下架");
                }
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
     * @return
     */
    public List<ShoppingCart> showShoppingCart() {
        return shoppingCartMapper.list(ShoppingCart.
                builder().
                userId(BaseContext.getCurrentId()).
                build());
    }

    /**
     * 减少购物车中商品数量
     * @param shoppingCartDTO
     */
    public void subShoppingCart(ShoppingCartDTO shoppingCartDTO) {
        ShoppingCart shoppingCart = new ShoppingCart();
        BeanUtils.copyProperties(shoppingCartDTO, shoppingCart);
        shoppingCart.setUserId(BaseContext.getCurrentId());

        List<ShoppingCart> list = shoppingCartMapper.list(shoppingCart);
        if (list == null || list.isEmpty()) {
            return;  // 商品不在购物车中，直接返回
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
     */
    public void cleanShoppingCart() {
        Long userId = BaseContext.getCurrentId();
        log.info("用户{}清空购物车", userId);
        shoppingCartMapper.deleteByUserId(userId);
    }
}
