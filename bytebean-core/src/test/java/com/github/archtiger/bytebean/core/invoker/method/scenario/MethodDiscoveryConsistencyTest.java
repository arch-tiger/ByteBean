package com.github.archtiger.bytebean.core.invoker.method.scenario;

import cn.hutool.core.util.ReflectUtil;
import com.github.archtiger.bytebean.core.support.model.MethodAccessMeta;
import com.github.archtiger.bytebean.core.support.resolver.ByteBeanMemberResolver;

import java.lang.reflect.Method;

/**
 * Hutool ReflectUtil、ByteBean ReflectUtil 与 ByteBeanMemberResolver 的方法发现结果对照测试。
 * <p>
 * 通过不同可见性和继承关系的方法，观察各工具在方法收集、过滤和去重上的差异。
 */
public class MethodDiscoveryConsistencyTest {
    /**
     * 父类夹具，覆盖 public/protected/default/private 四种可见性方法。
     */
    static class A {
        public int age;

        public int getAge() {
            return age;
        }

        public void aPublic() {
        }

        protected void aProtected() {
        }

        void aDefault() {
        }

        private void aPrivate() {
        }
    }

    /**
     * 子类夹具，继承 A 并声明新的 public 方法，用于观察继承链上的方法收集。
     */
    static class B extends A {
        public int age;

        public void bPublic() {
        }

        protected void bProtected() {
        }

        void bDefault() {
        }

        void aPrivate() {
        }

        private void bPrivate() {
        }
    }

    public static void main(String[] args) {
        Method[] declaredMethods = B.class.getDeclaredMethods();
        for (Method declaredMethod : declaredMethods) {
            System.out.println(declaredMethod.getName());
        }
        System.out.println("======================================");
        Method[] methods = B.class.getMethods();
        for (Method method : methods) {
            System.out.println(method.getName());
        }
        System.out.println("======================================");
        for (Method method : ReflectUtil.getMethods(B.class)) {
            System.out.println(method.getName());
        }
        System.out.println("======================================");
        for (MethodAccessMeta access : ByteBeanMemberResolver.resolveMethods(B.class)) {
            System.out.println(access.method().getName());
        }
    }
}
