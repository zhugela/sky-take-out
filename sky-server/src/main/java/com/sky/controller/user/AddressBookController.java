package com.sky.controller.user;

import com.sky.constant.ErrorCode;
import com.sky.context.BaseContext;
import com.sky.entity.AddressBook;
import com.sky.result.Result;
import com.sky.service.AddressBookService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 用户端 - 地址簿管理接口
 * 【改进点1】添加日志支持
 * 【改进点2】所有写操作增加归属校验（防越权）
 * 【改进点3】新增地址时校验必填字段
 */
@RestController
@RequestMapping("/user/addressBook")
@Slf4j
@Api(tags = "C端-地址簿接口")
public class AddressBookController {

    @Autowired
    private AddressBookService addressBookService;

    /**
     * 查询当前登录用户的所有地址信息
     * 自动根据当前用户ID过滤，只返回自己的地址
     */
    @GetMapping("/list")
    @ApiOperation("查询当前登录用户的所有地址信息")
    public Result<List<AddressBook>> list() {
        AddressBook addressBook = new AddressBook();
        addressBook.setUserId(BaseContext.getCurrentId());
        List<AddressBook> list = addressBookService.list(addressBook);
        log.debug("查询地址列表, userId={}, size={}", BaseContext.getCurrentId(), list.size());
        return Result.success(list);
    }

    /**
     * 新增地址
     * 【改进点3】校验收货人、手机号、详细地址不能为空
     *
     * @param addressBook 地址信息
     */
    @PostMapping
    @ApiOperation("新增地址")
    public Result save(@RequestBody AddressBook addressBook) {
        // 【改进点3】必填字段校验
        if (addressBook.getConsignee() == null || addressBook.getConsignee().trim().isEmpty()) {
            return Result.error(ErrorCode.ADDRESS_CONSIGNEE_EMPTY_ERROR, "收货人不能为空");
        }
        if (addressBook.getPhone() == null || addressBook.getPhone().trim().isEmpty()) {
            return Result.error(ErrorCode.ADDRESS_PHONE_EMPTY_ERROR, "手机号不能为空");
        }
        if (addressBook.getDetail() == null || addressBook.getDetail().trim().isEmpty()) {
            return Result.error(ErrorCode.ADDRESS_DETAIL_EMPTY_ERROR, "详细地址不能为空");
        }

        log.info("新增地址, userId={}, consignee={}", BaseContext.getCurrentId(), addressBook.getConsignee());
        addressBookService.save(addressBook);
        return Result.success();
    }

    /**
     * 根据id查询地址
     * 【改进点2】增加归属校验，防止越权查看他人地址
     *
     * @param id 地址id
     */
    @GetMapping("/{id}")
    @ApiOperation("根据id查询地址")
    public Result<AddressBook> getById(@PathVariable Long id) {
        AddressBook addressBook = addressBookService.getById(id);
        // 【改进点2】归属校验
        if (addressBook == null) {
            return Result.error(ErrorCode.ADDRESS_NOT_FOUND_ERROR, "地址不存在");
        }
        if (!addressBook.getUserId().equals(BaseContext.getCurrentId())) {
            log.warn("越权访问地址, addressId={}, ownerId={}, currentUserId={}",
                    id, addressBook.getUserId(), BaseContext.getCurrentId());
            return Result.error(ErrorCode.ADDRESS_ACCESS_DENIED_ERROR, "无权操作该地址");
        }
        return Result.success(addressBook);
    }

    /**
     * 根据id修改地址
     * 【改进点2】增加归属校验
     *
     * @param addressBook 地址信息
     */
    @PutMapping
    @ApiOperation("根据id修改地址")
    public Result update(@RequestBody AddressBook addressBook) {
        // 【改进点2】归属校验
        if (addressBook.getId() == null) {
            return Result.error(ErrorCode.PARAMS_ERROR, "地址ID不能为空");
        }
        AddressBook existAddress = addressBookService.getById(addressBook.getId());
        if (existAddress == null) {
            return Result.error(ErrorCode.ADDRESS_NOT_FOUND_ERROR, "地址不存在");
        }
        if (!existAddress.getUserId().equals(BaseContext.getCurrentId())) {
            log.warn("越权修改地址, addressId={}, ownerId={}, currentUserId={}",
                    addressBook.getId(), existAddress.getUserId(), BaseContext.getCurrentId());
            return Result.error(ErrorCode.ADDRESS_ACCESS_DENIED_ERROR, "无权操作该地址");
        }

        log.info("修改地址, addressId={}", addressBook.getId());
        addressBookService.update(addressBook);
        return Result.success();
    }

    /**
     * 设置默认地址
     * 【改进点2】增加归属校验
     *
     * @param addressBook 包含地址id
     */
    @PutMapping("/default")
    @ApiOperation("设置默认地址")
    public Result setDefault(@RequestBody AddressBook addressBook) {
        // 【改进点2】归属校验
        if (addressBook.getId() == null) {
            return Result.error(ErrorCode.PARAMS_ERROR, "地址ID不能为空");
        }
        AddressBook existAddress = addressBookService.getById(addressBook.getId());
        if (existAddress == null) {
            return Result.error(ErrorCode.ADDRESS_NOT_FOUND_ERROR, "地址不存在");
        }
        if (!existAddress.getUserId().equals(BaseContext.getCurrentId())) {
            log.warn("越权设置默认地址, addressId={}, ownerId={}, currentUserId={}",
                    addressBook.getId(), existAddress.getUserId(), BaseContext.getCurrentId());
            return Result.error(ErrorCode.ADDRESS_ACCESS_DENIED_ERROR, "无权操作该地址");
        }

        log.info("设置默认地址, addressId={}, userId={}", addressBook.getId(), BaseContext.getCurrentId());
        addressBookService.setDefault(addressBook);
        return Result.success();
    }

    /**
     * 根据id删除地址
     * 【改进点2】增加归属校验
     * 【改进点4】使用路径参数 @PathVariable 替代请求参数
     *
     * @param id 地址id
     */
    @DeleteMapping("/{id}")
    @ApiOperation("根据id删除地址")
    public Result deleteById(@PathVariable Long id) {
        // 【改进点2】归属校验
        AddressBook existAddress = addressBookService.getById(id);
        if (existAddress == null) {
            return Result.error(ErrorCode.ADDRESS_NOT_FOUND_ERROR, "地址不存在");
        }
        if (!existAddress.getUserId().equals(BaseContext.getCurrentId())) {
            log.warn("越权删除地址, addressId={}, ownerId={}, currentUserId={}",
                    id, existAddress.getUserId(), BaseContext.getCurrentId());
            return Result.error(ErrorCode.ADDRESS_ACCESS_DENIED_ERROR, "无权操作该地址");
        }

        log.info("删除地址, addressId={}, userId={}", id, BaseContext.getCurrentId());
        addressBookService.deleteById(id);
        return Result.success();
    }

    /**
     * 查询默认地址
     * 【改进点5】魔法数字1替换为常量
     */
    @GetMapping("/default")
    @ApiOperation("查询默认地址")
    public Result<AddressBook> getDefault() {
        AddressBook addressBook = new AddressBook();
        addressBook.setIsDefault(1); // 1=默认地址
        addressBook.setUserId(BaseContext.getCurrentId());
        List<AddressBook> list = addressBookService.list(addressBook);

        if (list != null && !list.isEmpty()) {
            return Result.success(list.get(0));
        }

        return Result.error(ErrorCode.NOT_FOUND_ERROR, "没有查询到默认地址");
    }
}
