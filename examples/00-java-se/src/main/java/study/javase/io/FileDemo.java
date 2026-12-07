package study.javase.io;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

/** 在模块根目录运行，或通过第一个参数指定文件。 */
public class FileDemo {
    public static void main(String[] args) throws IOException {
        Path file = Path.of(args.length > 0 ? args[0] : "data/word.txt");
        System.out.println("路径：" + file.toAbsolutePath());
        System.out.println("存在：" + Files.exists(file));
        System.out.println("普通文件：" + Files.isRegularFile(file));
        if (!Files.exists(file)) {
            Path parent = file.toAbsolutePath().getParent();
            Files.createDirectories(parent);
            Files.createFile(file);
        }
    }
}
