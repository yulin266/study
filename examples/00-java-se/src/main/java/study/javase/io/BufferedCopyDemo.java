package study.javase.io;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class BufferedCopyDemo {
    public static void main(String[] args) throws IOException {
        Path source = Path.of(args.length > 0 ? args[0] : "data/word.txt");
        Path target = Path.of(args.length > 1 ? args[1] : "target/word-copy.txt");
        if (source.toAbsolutePath().normalize().equals(target.toAbsolutePath().normalize())
                || (Files.exists(target) && Files.isSameFile(source, target))) {
            throw new IllegalArgumentException("源文件和目标文件不能相同");
        }
        Files.createDirectories(target.toAbsolutePath().getParent());
        try (var input = new BufferedInputStream(Files.newInputStream(source));
             var output = new BufferedOutputStream(Files.newOutputStream(target))) {
            byte[] buffer = new byte[1024];
            int length;
            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
        }
        System.out.println("已复制：" + target.toAbsolutePath());
    }
}
