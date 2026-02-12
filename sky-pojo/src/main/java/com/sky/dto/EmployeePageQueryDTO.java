package com.sky.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.io.Serializable;

@Data
public class EmployeePageQueryDTO implements Serializable {
    @NotNull(message = "page不能为空")
    @Min(value = 1, message = "page must be >= 1")
    private Integer page;

    @NotNull(message = "pageSize不能为空")
    @Min(value = 1, message = "pageSize must be between 1 and 100")
    @Max(value = 100, message = "pageSize must be between 1 and 100")
    private Integer pageSize;

    private String name;
    //员工姓名


    //页码



}
