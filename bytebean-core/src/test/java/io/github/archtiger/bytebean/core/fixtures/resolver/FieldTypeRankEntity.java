package io.github.archtiger.bytebean.core.fixtures.resolver;

/**
 * FT-014 排序夹具：九个字段类型段位各一个实例字段，源码声明顺序与段位顺序完全相反。
 * <p>
 * 预期解析顺序为 `byte` → `short` → `int` → `long` → `float` → `double` → `boolean` → `char` → 引用类型，
 * 若按声明顺序或名称排序则结果不同，可据此判定类型段位键生效。
 */
public class FieldTypeRankEntity {

    public String refField = "ref";

    public char charField;

    public boolean booleanField;

    public double doubleField;

    public float floatField;

    public long longField;

    public int intField;

    public short shortField;

    public byte byteField;
}
