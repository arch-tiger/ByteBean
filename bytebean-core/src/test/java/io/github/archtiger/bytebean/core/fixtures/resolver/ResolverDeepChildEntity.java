package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * 三层继承链的最底层夹具：在子类与父类之上补充多类字段、方法与构造器，验证深层解析完整性。
 */
public class ResolverDeepChildEntity extends ResolverChildEntity {

    /** 当前类 private 实例字段，进入索引。 */
    private String deepChildField = "deep-child";

    /** 与父子两层同名字段，三层各保留一项，当前类声明在前。 */
    public String publicField = "deep-public";

    /** protected long 实例字段，提供不同类型描述符。 */
    protected long deepCounter = 1L;

    /** final 实例字段，进入索引但不可写。 */
    public final int deepFinalField = 7;

    /** static 字段不属于实例成员，不进入索引。 */
    public static String deepStaticField = "deep-static";

    /** public 无参构造器。 */
    public ResolverDeepChildEntity() {
        super();
    }

    /**
     * public 单参构造器，透传给父类构造器。
     *
     * @param value 透传给父类的 int 值
     */
    public ResolverDeepChildEntity(int value) {
        super(value);
    }

    /**
     * protected 单参构造器，验证深层继承下非 public 构造器同样进入索引。
     *
     * @param value 透传给父类的 long 值
     */
    protected ResolverDeepChildEntity(long value) {
        super(value);
    }

    /**
     * private 单参构造器，验证深层继承下 private 构造器同样进入索引。
     *
     * @param value 透传给父类的 String 值
     */
    private ResolverDeepChildEntity(String value) {
        super(value);
    }

    @Override
    public String getValue() {
        return "deep-child";
    }

    /** public 实例方法，进入索引。 */
    public void deepPublic() {
    }

    /** private 实例方法，进入索引。 */
    private void deepPrivate() {
    }

    /**
     * protected 带参实例方法，进入索引。
     *
     * @param value 入参
     * @return 原值
     */
    protected int deepProtected(int value) {
        return value;
    }

    /** static 方法不属于实例方法，不进入索引。 */
    public static void deepStatic() {
    }
}
