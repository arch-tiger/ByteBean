package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 子类夹具：覆盖同名字段遮蔽、全部可见性构造器、覆写与重载方法。
 */
public class ResolverChildEntity extends ResolverParentEntity {

    /** 当前类 private 实例字段，应进入索引。 */
    private String childField = "child";

    /** 与父类同名字段，父子各保留一项，子类声明在前。 */
    public String publicField = "child-public";

    /** public 无参构造器。 */
    public ResolverChildEntity() {
    }

    /** public 单参构造器。 */
    public ResolverChildEntity(int value) {
    }

    /** protected 单参构造器，按 README 规则进入索引。 */
    protected ResolverChildEntity(long value) {
    }

    /** 包私有单参构造器，按 README 规则进入索引。 */
    ResolverChildEntity(String value) {
    }

    /** private 单参构造器，按 README 规则进入索引。 */
    private ResolverChildEntity(double value) {
    }

    @Override
    public String getValue() {
        return "child";
    }

    /** public 实例方法，应进入索引。 */
    public void childPublic() {
    }

    /** private 实例方法，按 README 规则进入索引。 */
    private void childPrivate() {
    }

    /** static 方法不属于实例方法，不进入索引。 */
    public static void childStatic() {
    }

    /** 重载方法：int 参数版本，按描述符排序在 String 版本之前。 */
    public int overloaded(int value) {
        return value;
    }

    /** 重载方法：String 参数版本。 */
    public int overloaded(String value) {
        return value.length();
    }
}
