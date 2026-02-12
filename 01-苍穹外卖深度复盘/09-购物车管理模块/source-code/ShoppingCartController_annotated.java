package com.sky.controller.user;

import com.sky.dto.ShoppingCartDTO;
import com.sky.entity.ShoppingCart;
import com.sky.result.Result;
import com.sky.service.ShoppingCartService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 用户端 - 购物车接口
 *
 * 【关键设计】
 * 1. 仅用户端（/user/shoppingCart），管理端无购物车接口
 * 2. 4个接口：添加(add)、查看(list)、减少(sub)、清空(clean)
 * 3. 所有操作自动绑定当前登录用户（BaseContext.getCurrentId()）
 * 4. 数据隔离：每个用户只能操作自己的购物车
 */
@RestController
@RequestMapping("/user/shoppingCart")
@Slf4j
@Api(tags = "C端-购物车接口")
public class ShoppingCartController {

    @Autowired
    private ShoppingCartService shoppingCartService;

    /**
     * 添加购物车
     *
     * 【业务逻辑】
     * - dishId 和 setmealId 只能传一个（互斥校验）
     * - 已存在则数量+1，不存在则新增一条记录
     * - 同一菜品不同口味视为不同商品（dishFlavor区分）
     *
     * @param shoppingCartDTO 购物车DTO（dishId/setmealId/dishFlavor）
     */
    @PostMapping("/add")
    @ApiOperation("添加购物车")
    public Result<String> add(@RequestBody ShoppingCartDTO shoppingCartDTO) {
        log.info("添加购物车：{}", shoppingCartDTO);
        shoppingCartService.addShoppingCart(shoppingCartDTO);
        return Result.success();
    }

    /**
     * 查看购物车
     *
     * 【业务逻辑】
     * - 查询当前用户的所有购物车数据
     * - 按创建时间倒序排列
     *
     * @return 购物车列表
     */
    @GetMapping("/list")
    @ApiOperation("查看购物车")
    public Result<List<ShoppingCart>> list() {
        return Result.success(shoppingCartService.showShoppingCart());
    }

    /**
     * 减少购物车中商品数量
     *
     * 【业务逻辑】
     * - 数量 > 1 则减1
     * - 数量 = 1 则删除该条记录
     * - 商品不存在则静默返回（幂等设计）
     *
     * @param shoppingCartDTO 购物车DTO
     */
    @PostMapping("/sub")
    @ApiOperation("减少购物车中商品数量")
    public Result<String> sub(@RequestBody ShoppingCartDTO shoppingCartDTO) {
        log.info("减少购物车商品：{}", shoppingCartDTO);
        shoppingCartService.subShoppingCart(shoppingCartDTO);
        return Result.success();
    }

    /**
     * 清空购物车商品
     *
     * 【业务逻辑】
     * - 删除当前用户的所有购物车数据
     * - 下单成功后也会自动调用此逻辑
     */
    @DeleteMapping("/clean")
    @ApiOperation("清空购物车商品")
    public Result<String> clean() {
        shoppingCartService.cleanShoppingCart();
        return Result.success();
    }
}
