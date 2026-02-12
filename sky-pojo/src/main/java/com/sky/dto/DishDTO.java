package com.sky.dto;

import com.sky.entity.DishFlavor;
import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
public class DishDTO implements Serializable {

    // 主键（新增时为空，修改时必填）
    private Long id;
    
    // 菜品名称
    @NotBlank(message = "菜品名称不能为空")
    @Size(min = 2, max = 32, message = "菜品名称长度应在2-32位之间")
    private String name;
    
    // 菜品分类id
    @NotNull(message = "分类ID不能为空")
    private Long categoryId;
    
    // 菜品价格
    @NotNull(message = "菜品价格不能为空")
    @DecimalMin(value = "0.01", message = "菜品价格必须大于0")
    @DecimalMax(value = "99999.99", message = "菜品价格不能超过99999.99")
    private BigDecimal price;
    
    // 图片
    private String image;
    
    // 描述信息
    @Size(max = 255, message = "描述信息不能超过255个字符")
    private String description;
    
    // 0 停售 1 起售
    private Integer status;
    
    // 口味（嵌套校验）
    @Valid
    private List<DishFlavor> flavors = new ArrayList<>();

}
