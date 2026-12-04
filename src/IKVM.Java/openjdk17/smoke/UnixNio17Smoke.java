import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;

public class UnixNio17Smoke {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("ikvm17-nio-");
        Path source = dir.resolve("source.txt");
        Path target = dir.resolve("target.txt");
        try {
            Files.writeString(source, "ikvm17");
            require(Files.size(source) == 6, "file size");
            require(Files.getAttribute(source, "unix:mode") instanceof Integer, "Unix file mode");
            if (System.getProperty("os.name").startsWith("Mac")) {
                require("text/plain".equals(Files.probeContentType(source)), "macOS content type");
            }
            Files.move(source, target);
            require(Files.notExists(source) && Files.isRegularFile(target), "file rename");

            try (FileChannel channel = FileChannel.open(target, READ, WRITE)) {
                MappedByteBuffer mapped = channel.map(FileChannel.MapMode.READ_WRITE, 0, channel.size());
                mapped.load();
                require(mapped.get(0) == 'i', "mapped file read");
                mapped.put(0, (byte) 'I');
                mapped.force();
            }

            require(Files.readString(target).equals("Ikvm17"), "mapped file write");
            System.out.println("Java 17 Unix NIO and mapped buffer OK");
        } finally {
            Files.deleteIfExists(target);
            Files.deleteIfExists(source);
            Files.delete(dir);
        }
    }

    private static void require(boolean condition, String detail) {
        if (!condition)
            throw new AssertionError(detail);
    }
}
