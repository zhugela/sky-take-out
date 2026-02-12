package com.sky.dto;

import com.sky.entity.DishFlavor;
import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 🍲 菜品数据传输对象
 * 
 * 【用途】
 * - 新增菜品时接收前端参数
 * - 修改菜品时接收前端参数
 * 
 * 【与 Dish 实体的区别】
 * - DTO 包含口味列表（业务需要一次性传递菜品和口味）
 * - DTO 不包含审计字段（createTime 等由 AOP 自动填充）
 * 
 * 【口味数据结构】
 * flavors 是 List<DishFlavor>，每个 DishFlavor 包含：
 * - name：口味名称（如：甜度、辣度）
 * - value：口味选项（JSON数组，如：["无糖","少糖","半糖"]）
 * 
 * 【⚠️ 当前问题 - 缺少参数校验】
 * 所有字段都没有校验注解，可能导致：
 * - name 为空或过长
 * - categoryId 为空
 * - price 为负数或为空
 * - description 超长
 * 
 * 【✅ 改进方案】
 * 添加 JSR-303 校验注解（见下方注释示例）
 */
@Data
public class DishDTO implements Serializable {

    /**
     * 菜品ID
     * - 新增时为空
     * - 修改时必传
     */
    private Long id;
    
    /**
     * 菜品名称
     * 
     * 【当前】无校验
     * 
     * 【改进】
     * @NotBlank(message = "菜品名称不能为空")
     * @Size(min = 2, max = 32, message = "菜品名称长度应在2-32位之间")
     */
    private String name;
    
    /**
     * 分类ID
     * 
     * 【当前】无校验
     * 
     * 【改进】
     * @NotNull(message = "分类ID不能为空")
     */
    private Long categoryId;
    
    /**
     * 菜品价格
     * 
     * 【当前】无校验，可以传负数
     * 
     * 【改进】
     * @NotNull(message = "菜品价格不能为空")
     * @DecimalMin(value = "0.01", message = "菜品价格必须大于0")
     * @DecimalMax(value = "99999.99", message = "菜品价格不能超过99999.99")
     */
    private BigDecimal price;
    
    /**
     * 图片URL
     * 
     * 【说明】
     * - 图片通过文件上传接口上传到 OSS/MinIO
     * - 这里存储的是图片URL
     */
    private String image;
    
    /**
     * 描述信息
     * 
     * 【当前】无校验
     * 
     * 【改进】
     * @Size(max = 255, message = "描述信息不能超过255个字符")
     */
    private String description;
    
    /**
     * 状态：0停售 1起售
     * 
     * 【说明】
     * - 新增时可以指定初始状态
     * - 通常新增菜品默认是停售状态，配置完成后再起售
     */
    private Integer status;
    
    /**
     * 口味列表
     * 
     * 【数据结构示例】
     * [
     *   {
     *     "name": "甜度",
     *     "value": "[\"无糖\",\"少糖\",\"半糖\",\"多糖\",\"全糖\"]"
     *   },
     *   {
     *     "name": "辣度",
     *     "value": "[\"不辣\",\"微辣\",\"中辣\",\"重辣\"]"
     *   }
     * ]
     * 
     * 【注意】
     * - value 字段是 JSON 字符串，不是 JSON 对象
     * - 前端传递时需要将数组序列化为字符串
     * 
     * 【当前】无校验
     * 
     * 【改进】
     * @Valid  // 嵌套校验
     * 并在 DishFlavor 类上添加：
     * @NotBlank(message = "口味名称不能为空") on name
     * @NotBlank(message = "口味选项不能为空") on value
     */
    private List<DishFlavor> flavors = new ArrayList<>();

}



