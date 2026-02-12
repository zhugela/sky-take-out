/**
 * ============================================================
 * 文件: BaseContext.java
 * 模块: 用户上下文（ThreadLocal封装）
 * 路径: sky-common/src/main/java/com/sky/context/
 * ============================================================
 * 
 * 【用途】
 * 在一次请求中，任何地方都可以获取当前登录用户的ID
 * 无需通过方法参数层层传递
 * 
 * 【使用场景】
 * 1. 拦截器：解析JWT后存入用户ID
 * 2. Service：获取当前操作人ID（用于审计字段）
 * 3. 自动填充：创建人、修改人字段赋值
 * 
 * 【生命周期】
 * 拦截器preHandle → set用户ID
 *      ↓
 * Controller/Service → get用户ID
 *      ↓
 * 拦截器afterCompletion → remove清理
 */
package com.sky.context;

public class BaseContext {

    /**
     * ThreadLocal变量
     * 
     * 【原理】
     * 每个线程都有自己的ThreadLocalMap，存储线程私有数据
     * ThreadLocal作为key，存储的值作为value
     * 
     * 【为什么用static】
     * ThreadLocal本身只是一个"钥匙"，真正的数据存在每个线程的map里
     * 所以static不会导致数据共享，反而方便全局调用
     */
    public static ThreadLocal<Long> threadLocal = new ThreadLocal<>();

    /**
     * 存储当前用户ID
     * 
     * 【调用时机】
     * JwtTokenAdminInterceptor.preHandle() 中调用
     * 
     * 【底层原理】
     * Thread.currentThread().threadLocals.set(this, id)
     */
    public static void setCurrentId(Long id) {
        threadLocal.set(id);
    }

    /**
     * 获取当前用户ID
     * 
     * 【调用时机】
     * 1. EmployeeServiceImpl.save() - 设置创建人ID
     * 2. AutoFillAspect - 自动填充公共字段
     * 
     * 【使用示例】
     * employee.setCreateUser(BaseContext.getCurrentId());
     */
    public static Long getCurrentId() {
        return threadLocal.get();
    }

    /**
     * 清除当前用户ID
     * 
     * 【调用时机】
     * JwtTokenAdminInterceptor.afterCompletion() 中调用
     * 
     * 【为什么必须清理】
     * 1. Tomcat使用线程池，线程会被复用
     * 2. 不清理会导致：
     *    - 内存泄漏（value无法被GC）
     *    - 数据串用（下次请求可能获取到错误的用户ID）
     */
    public static void removeCurrentId() {
        threadLocal.remove();
    }
}

/**
 * ============================================================
 * 【深入理解ThreadLocal】
 * ============================================================
 * 
 * 1. 数据结构
 *    
 *    Thread对象:
 *    ┌─────────────────────────────────────┐
 *    │  threadLocals: ThreadLocalMap       │
 *    │  ┌─────────────────────────────┐    │
 *    │  │ Entry[0]: key=TL1, value=v1│    │
 *    │  │ Entry[1]: key=TL2, value=v2│    │
 *    │  └─────────────────────────────┘    │
 *    └─────────────────────────────────────┘
 *    
 *    TL1、TL2是不同的ThreadLocal对象
 *    v1、v2是存储的值
 * 
 * 2. 内存泄漏原理
 *    
 *    Entry的key是弱引用：
 *    static class Entry extends WeakReference<ThreadLocal<?>> {
 *        Object value;  // 强引用
 *    }
 *    
 *    场景：
 *    ThreadLocal tl = new ThreadLocal();
 *    tl.set(bigObject);
 *    tl = null;  // ThreadLocal对象被GC
 *    
 *    此时：
 *    - Entry的key变成null（弱引用被回收）
 *    - Entry的value还在（强引用）
 *    - 无法访问这个value，但也无法回收 → 内存泄漏
 *    
 *    解决：
 *    使用完后调用 remove()
 * 
 * 3. 使用规范
 *    
 *    try {
 *        threadLocal.set(value);
 *        // 业务逻辑
 *    } finally {
 *        threadLocal.remove();  // 必须清理
 *    }
 *    
 *    在Web应用中，通常在拦截器afterCompletion中清理
 * 
 * ============================================================
 * 【扩展：InheritableThreadLocal】
 * ============================================================
 * 
 * 普通ThreadLocal不能传递给子线程
 * InheritableThreadLocal可以：
 * 
 * InheritableThreadLocal<String> itl = new InheritableThreadLocal<>();
 * itl.set("parent-value");
 * 
 * new Thread(() -> {
 *     System.out.println(itl.get());  // 能获取到 "parent-value"
 * }).start();
 * 
 * 注意：线程池场景下仍然有问题，推荐使用TransmittableThreadLocal
 */


