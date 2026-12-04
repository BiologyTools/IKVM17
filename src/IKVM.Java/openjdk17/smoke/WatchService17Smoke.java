import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.util.concurrent.TimeUnit;

public final class WatchService17Smoke {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("ikvm17-watch-");
        Path file = directory.resolve("created.txt");
        try (var watcher = directory.getFileSystem().newWatchService()) {
            var registered = directory.register(watcher, StandardWatchEventKinds.ENTRY_CREATE);
            Files.createFile(file);

            var key = watcher.poll(10, TimeUnit.SECONDS);
            if (key != registered || key.pollEvents().stream().noneMatch(event ->
                    event.kind() == StandardWatchEventKinds.ENTRY_CREATE && file.getFileName().equals(event.context()))) {
                throw new AssertionError("WatchService did not report the created file");
            }
            if (!key.reset()) {
                throw new AssertionError("WatchService key became invalid");
            }
            System.out.println("Java 17 WatchService file creation OK");
        } finally {
            Files.deleteIfExists(file);
            Files.delete(directory);
        }
    }
}
