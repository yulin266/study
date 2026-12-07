package study.javase.strings;

public class StringDemo {
    public static void main(String[] args) {
        String original = "Java";
        String sameValue = new String("Java");
        System.out.println("引用相同：" + (original == sameValue));
        System.out.println("内容相同：" + original.equals(sameValue));
        System.out.println("拼接：" + new StringBuilder(original).append(" 学习笔记"));
        System.out.println("去除首尾空白：" + "  hello  ".trim());
    }
}
