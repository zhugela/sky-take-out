package com.sky.service.impl;

import com.sky.dto.GoodsSalesDTO;
import com.sky.entity.Orders;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.UserMapper;
import com.sky.service.ReportService;
import com.sky.service.WorkspaceService;
import com.sky.vo.*;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang.StringUtils;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * 📊 数据统计报表 Service 实现类
 *
 * 【已实现的7个改进点】：
 * ✅ 改进点1：SUM空值防御 — GROUP BY无数据的天，用 getOrDefault(date, 0.0) 自动填0
 * ✅ 改进点2：除零异常防护 — 计算完成率前判断分母不为0
 * ✅ 改进点3：Map泛型规范化 — 全部使用 Map<String, Object>，消除编译警告
 * ✅ 改进点4：逐天查询性能优化 — GROUP BY DATE，N次查询→1次
 * ✅ 改进点5：报表导出并行化 — CompletableFuture + 有界线程池(10线程)
 * ✅ 改进点6：Stream空列表安全 — mapToInt().sum() 替代 reduce().get()
 * ✅ 改进点7：响应头规范化 — Content-Type + Content-Disposition
 *
 * 【核心设计】：
 * 1. GROUP BY DATE 模式：将逐天循环查询优化为SQL层面一次查询
 * 2. Java端Map补齐：对GROUP BY结果补齐无数据的日期（默认0）
 * 3. 服务复用：报表导出复用 WorkspaceService.getBusinessData()
 * 4. 并行查询：导出时用 CompletableFuture 并行查30天明细
 *
 * 【依赖关系】：
 * - OrderMapper：sumByDateRange（营业额）、countByDateRange（订单数）、getSalesTop10
 * - UserMapper：countByDateRange（新增用户）、countByMap（累计基数）
 * - WorkspaceService：报表导出复用 getBusinessData()
 */
@Service
@Slf4j
public class ReportServiceImpl implements ReportService {

    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private WorkspaceService workspaceService;

    // ============================================================
    // 公共工具方法（消除重复代码）
    // ============================================================

    /**
     * 构建从 begin 到 end 的连续日期列表
     *
     * 【设计说明】：
     * 使用 isAfter 判断替代 equals，更安全（能处理 begin > end 的异常情况）
     */
    private List<LocalDate> buildDateList(LocalDate begin, LocalDate end) {
        List<LocalDate> dateList = new ArrayList<>();
        LocalDate current = begin;
        while (!current.isAfter(end)) {
            dateList.add(current);
            current = current.plusDays(1);
        }
        return dateList;
    }

    /**
     * 将 Mapper 返回的 List<Map> 转为 Map<LocalDate, Double>
     *
     * 【类型转换说明】：
     * - MySQL DATE() → java.sql.Date → toString → LocalDate.parse（最安全的转换方式）
     * - MySQL SUM() → java.math.BigDecimal（DECIMAL列）→ ((Number) x).doubleValue()
     * - 用 Number 父类统一处理 Double/BigDecimal/Long 等各种数值类型
     */
    private Map<LocalDate, Double> toDoubleDateMap(List<Map<String, Object>> results, String valueKey) {
        Map<LocalDate, Double> map = new HashMap<>();
        for (Map<String, Object> row : results) {
            LocalDate date = LocalDate.parse(row.get("date").toString());
            Double value = ((Number) row.get(valueKey)).doubleValue();
            map.put(date, value);
        }
        return map;
    }

    /**
     * 将 Mapper 返回的 List<Map> 转为 Map<LocalDate, Integer>
     */
    private Map<LocalDate, Integer> toIntDateMap(List<Map<String, Object>> results, String valueKey) {
        Map<LocalDate, Integer> map = new HashMap<>();
        for (Map<String, Object> row : results) {
            LocalDate date = LocalDate.parse(row.get("date").toString());
            Integer value = ((Number) row.get(valueKey)).intValue();
            map.put(date, value);
        }
        return map;
    }

    // ============================================================
    // 1. 营业额统计
    // 【改进点3】Map泛型 + 【改进点4】GROUP BY优化
    // ============================================================

    /**
     * 📈 根据时间区间统计营业额
     *
     * 【优化前】：N天 = N次DB查询（逐天循环 sumByMap）
     * 【优化后】：1次 GROUP BY DATE 查询 + Java端补齐空缺日期
     *
     * 【算法步骤】：
     * 1. 一次 GROUP BY DATE 查询，得到有数据的天的营业额
     * 2. 转为 Map<LocalDate, Double> 方便O(1)查找
     * 3. 生成完整日期列表，无数据的天用 getOrDefault 填0.0
     * 4. 逗号拼接返回
     *
     * 【关键SQL】：
     * SELECT DATE(order_time) as date, SUM(amount) as turnover
     * FROM orders WHERE status = 5 AND order_time BETWEEN ? AND ?
     * GROUP BY DATE(order_time) ORDER BY date
     */
    public TurnoverReportVO getTurnover(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);

        // ✅ 【改进点3】泛型Map + 【改进点4】一次GROUP BY查询
        Map<String, Object> params = new HashMap<>();
        params.put("status", Orders.COMPLETED);
        params.put("begin", beginTime);
        params.put("end", endTime);
        List<Map<String, Object>> results = orderMapper.sumByDateRange(params);

        // 转为 Map<LocalDate, Double>
        Map<LocalDate, Double> turnoverMap = toDoubleDateMap(results, "turnover");

        // 生成完整日期列表，无数据的天填0.0（✅ 改进点1：隐式空值防御）
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Double> turnoverList = new ArrayList<>();
        for (LocalDate date : dateList) {
            turnoverList.add(turnoverMap.getOrDefault(date, 0.0));
        }

        return TurnoverReportVO.builder()
                .dateList(StringUtils.join(dateList, ","))
                .turnoverList(StringUtils.join(turnoverList, ","))
                .build();
    }

    // ============================================================
    // 2. 用户统计
    // 【改进点3】Map泛型 + 【改进点4】GROUP BY + 累计基数算法
    // ============================================================

    /**
     * 👥 根据时间区间统计用户数量
     *
     * 【优化前】：N天 × 2次查询 = 2N次DB查询
     * 【优化后】：只需2次查询
     *   1次 GROUP BY → 每天新增用户数
     *   1次 COUNT → begin前一天的累计用户总数（作为基数）
     *
     * 【巧妙设计——累计基数算法】：
     * - 不再逐天查总用户数，而是：
     *   ① 查 begin-1 天的总用户数作为基数
     *   ② 遍历每天，基数 += 当天新增用户 = 当天总用户数
     * - 这样从 2N 次查询降到了 2 次
     */
    @Override
    public UserReportVO getUserStatistics(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);

        // ✅ 1次 GROUP BY 查询所有天的新增用户数
        Map<String, Object> params = new HashMap<>();
        params.put("begin", beginTime);
        params.put("end", endTime);
        List<Map<String, Object>> results = userMapper.countByDateRange(params);
        Map<LocalDate, Integer> newUserMap = toIntDateMap(results, "count");

        // ✅ 1次查询：begin 前一天的累计用户总数（作为基数）
        Map<String, Object> baseParams = new HashMap<>();
        baseParams.put("end", LocalDateTime.of(begin.minusDays(1), LocalTime.MAX));
        Integer baseTotal = userMapper.countByMap(baseParams);
        baseTotal = baseTotal == null ? 0 : baseTotal;

        // Java端：遍历日期，累加新增用户得到每天总用户数
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Integer> newUserList = new ArrayList<>();
        List<Integer> totalUserList = new ArrayList<>();

        int runningTotal = baseTotal;  // 累计器，初始值为基数
        for (LocalDate date : dateList) {
            int newUser = newUserMap.getOrDefault(date, 0);  // 无数据的天为0
            runningTotal += newUser;                          // 累加
            newUserList.add(newUser);
            totalUserList.add(runningTotal);                  // 当天总用户
        }

        return UserReportVO.builder()
                .dateList(StringUtils.join(dateList, ","))
                .newUserList(StringUtils.join(newUserList, ","))
                .totalUserList(StringUtils.join(totalUserList, ","))
                .build();
    }

    // ============================================================
    // 3. 订单统计
    // 【改进点3】Map泛型 + 【改进点4】GROUP BY + 【改进点6】Stream安全
    // ============================================================

    /**
     * 📋 根据时间区间统计订单数量
     *
     * 【优化前】：2N次查询 + reduce().get() 不安全
     * 【优化后】：2次 GROUP BY 查询 + mapToInt().sum() 安全求和
     */
    public OrderReportVO getOrderStatistics(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);

        // ✅ 1次查询：所有天的总订单数（status=null，不限状态）
        Map<String, Object> allParams = new HashMap<>();
        allParams.put("begin", beginTime);
        allParams.put("end", endTime);
        List<Map<String, Object>> allResults = orderMapper.countByDateRange(allParams);
        Map<LocalDate, Integer> orderCountMap = toIntDateMap(allResults, "count");

        // ✅ 1次查询：所有天的有效订单数（status=5，已完成）
        Map<String, Object> validParams = new HashMap<>();
        validParams.put("status", Orders.COMPLETED);
        validParams.put("begin", beginTime);
        validParams.put("end", endTime);
        List<Map<String, Object>> validResults = orderMapper.countByDateRange(validParams);
        Map<LocalDate, Integer> validOrderCountMap = toIntDateMap(validResults, "count");

        // 生成日期列表和每天的数据
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Integer> orderCountList = new ArrayList<>();
        List<Integer> validOrderCountList = new ArrayList<>();

        for (LocalDate date : dateList) {
            orderCountList.add(orderCountMap.getOrDefault(date, 0));
            validOrderCountList.add(validOrderCountMap.getOrDefault(date, 0));
        }

        // ✅ 【改进点6】mapToInt().sum() 空列表时安全返回0
        int totalOrderCount = orderCountList.stream().mapToInt(Integer::intValue).sum();
        int validOrderCount = validOrderCountList.stream().mapToInt(Integer::intValue).sum();

        // ✅ 【改进点2】除零防御
        Double orderCompletionRate = 0.0;
        if (totalOrderCount != 0) {
            orderCompletionRate = (double) validOrderCount / totalOrderCount;
        }

        return OrderReportVO.builder()
                .dateList(StringUtils.join(dateList, ","))
                .orderCountList(StringUtils.join(orderCountList, ","))
                .validOrderCountList(StringUtils.join(validOrderCountList, ","))
                .totalOrderCount(totalOrderCount)
                .validOrderCount(validOrderCount)
                .orderCompletionRate(orderCompletionRate)
                .build();
    }

    // ============================================================
    // 4. 销量排名Top10（原本就是1次查询，无需优化）
    // ============================================================

    /**
     * 🏆 查询指定时间区间内的销量排名Top10
     *
     * 【SQL核心】：
     * SELECT od.name, SUM(od.number) number
     * FROM order_detail od JOIN orders o ON od.order_id = o.id
     * WHERE o.status = 5 AND order_time BETWEEN ? AND ?
     * GROUP BY name ORDER BY number DESC LIMIT 10
     */
    public SalesTop10ReportVO getSalesTop10(LocalDate begin, LocalDate end) {
        LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);
        List<GoodsSalesDTO> goodsSalesDTOList = orderMapper.getSalesTop10(beginTime, endTime);

        String nameList = StringUtils.join(
                goodsSalesDTOList.stream().map(GoodsSalesDTO::getName).collect(Collectors.toList()), ",");
        String numberList = StringUtils.join(
                goodsSalesDTOList.stream().map(GoodsSalesDTO::getNumber).collect(Collectors.toList()), ",");

        return SalesTop10ReportVO.builder()
                .nameList(nameList)
                .numberList(numberList)
                .build();
    }

    // ============================================================
    // 5. 导出运营数据报表
    // 【改进点5】CompletableFuture并行 + 【改进点7】响应头
    // ============================================================

    /**
     * 📥 导出近30天的运营数据报表
     *
     * 【优化前】：串行执行30次 getBusinessData 查询
     * 【优化后】：
     *   ✅ 改进点7：设置Excel响应头（Content-Type + Content-Disposition）
     *   ✅ 改进点5：CompletableFuture + 有界线程池(10线程)并行查询
     *
     * 【整体流程】：
     * 1. 设置响应头
     * 2. 查询30天概览数据（1次查询）
     * 3. 加载Excel模板
     * 4. 填充概览数据
     * 5. 并行提交30个明细查询任务
     * 6. 按顺序join结果并填充Excel
     * 7. 输出流下载
     * 8. finally关闭线程池
     */
    public void exportBusinessData(HttpServletResponse response) {
        // ✅ 【改进点7】设置响应头
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition",
                "attachment; filename=business_report_" + LocalDate.now() + ".xlsx");

        LocalDate begin = LocalDate.now().minusDays(30);
        LocalDate end = LocalDate.now().minusDays(1);

        // 查询30天概览数据（复用WorkspaceService）
        BusinessDataVO businessData = workspaceService.getBusinessData(
                LocalDateTime.of(begin, LocalTime.MIN),
                LocalDateTime.of(end, LocalTime.MAX));

        InputStream inputStream = this.getClass().getClassLoader()
                .getResourceAsStream("template/运营数据报表模板.xlsx");

        // ✅ 【改进点5】有界线程池，限制10并发防止DB连接池耗尽
        ExecutorService executor = Executors.newFixedThreadPool(10);
        try {
            XSSFWorkbook excel = new XSSFWorkbook(inputStream);
            XSSFSheet sheet = excel.getSheet("Sheet1");

            // 填充概览数据
            sheet.getRow(1).getCell(1).setCellValue(begin + "至" + end);
            XSSFRow row = sheet.getRow(3);
            row.getCell(2).setCellValue(businessData.getTurnover());
            row.getCell(4).setCellValue(businessData.getOrderCompletionRate());
            row.getCell(6).setCellValue(businessData.getNewUsers());
            row = sheet.getRow(4);
            row.getCell(2).setCellValue(businessData.getValidOrderCount());
            row.getCell(4).setCellValue(businessData.getUnitPrice());

            // ✅ 【改进点5】并行提交30个查询任务
            List<CompletableFuture<BusinessDataVO>> futures = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                LocalDate date = begin.plusDays(i);
                futures.add(CompletableFuture.supplyAsync(() ->
                        workspaceService.getBusinessData(
                                LocalDateTime.of(date, LocalTime.MIN),
                                LocalDateTime.of(date, LocalTime.MAX)
                        ), executor));
            }

            // 按顺序join结果并填充Excel（保证行顺序正确）
            for (int i = 0; i < 30; i++) {
                LocalDate date = begin.plusDays(i);
                BusinessDataVO dailyData = futures.get(i).join();
                row = sheet.getRow(7 + i);
                row.getCell(1).setCellValue(date.toString());
                row.getCell(2).setCellValue(dailyData.getTurnover());
                row.getCell(3).setCellValue(dailyData.getValidOrderCount());
                row.getCell(4).setCellValue(dailyData.getOrderCompletionRate());
                row.getCell(5).setCellValue(dailyData.getUnitPrice());
                row.getCell(6).setCellValue(dailyData.getNewUsers());
            }

            // 输出流下载
            ServletOutputStream out = response.getOutputStream();
            excel.write(out);
            out.flush();
            out.close();
            excel.close();

        } catch (IOException e) {
            log.error("导出运营数据报表失败", e);
        } finally {
            // ✅ 确保线程池关闭，释放资源
            executor.shutdown();
        }
    }
}


