import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeSupport;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

public final class Desktop17Smoke {
    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        ModuleLayer layer = ModuleLayer.boot();
        Module desktop = layer.findModule("java.desktop").orElseThrow();
        check(BufferedImage.class.getModule() == desktop && ImageIO.class.getModule() == desktop,
                "Unexpected desktop module identity");
        check(desktop.getClassLoader() == null, "Expected the bootstrap class loader for java.desktop");
        ClassLoader applicationLoader = Desktop17Smoke.class.getClassLoader();
        check(applicationLoader.loadClass(Desktop17Smoke.class.getName()) == Desktop17Smoke.class,
                "Application class loader could not reload the fixture");
        for (String dependency : List.of("java.datatransfer", "java.prefs", "java.xml")) {
            check(desktop.canRead(layer.findModule(dependency).orElseThrow()), "Missing desktop dependency " + dependency);
        }

        var bean = new PropertyChangeSupport(new Object());
        var events = new ArrayList<PropertyChangeEvent>();
        bean.addPropertyChangeListener(events::add);
        bean.firePropertyChange("width", 2, 4);
        check(events.size() == 1 && events.get(0).getPropertyName().equals("width")
                && events.get(0).getOldValue().equals(2) && events.get(0).getNewValue().equals(4),
                "Unexpected property change event");

        check(GraphicsEnvironment.isHeadless(), "Expected headless AWT");
        ImageIO.setUseCache(false);
        checkPng();
        checkTiff();
        System.out.println("Java 17 headless graphics, PNG, and 16-bit TIFF OK");
        if (args.length == 1 && args[0].equals("--native")) {
            checkText();
            checkJpeg();
            System.out.println("Java 17 headless text and JPEG OK");
        }
    }

    private static void checkPng() throws Exception {
        var source = new BufferedImage(4, 3, BufferedImage.TYPE_INT_ARGB);
        source.setRGB(1, 2, 0xFF203040);
        Graphics2D graphics = source.createGraphics();
        try {
            graphics.setColor(Color.RED);
            graphics.fillRect(0, 0, 1, 1);
        } finally {
            graphics.dispose();
        }

        BufferedImage decoded = roundTrip(source, "png");
        check(decoded.getRGB(0, 0) == 0xFFFF0000 && decoded.getRGB(1, 2) == 0xFF203040
                && decoded.getRGB(3, 2) == 0, "PNG round trip changed the pixels");
    }

    private static void checkTiff() throws Exception {
        var source = new BufferedImage(4, 3, BufferedImage.TYPE_USHORT_GRAY);
        source.getRaster().setSample(1, 2, 0, 50000);
        source.getRaster().setSample(3, 0, 0, 65535);
        BufferedImage decoded = roundTrip(source, "tiff");
        check(decoded.getSampleModel().getSampleSize(0) == 16 && decoded.getRaster().getSample(1, 2, 0) == 50000
                && decoded.getRaster().getSample(3, 0, 0) == 65535, "TIFF round trip changed the 16-bit samples");
    }

    private static void checkText() {
        var image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.BLACK);
            graphics.setFont(new Font(Font.DIALOG, Font.PLAIN, 18));
            graphics.drawString("IKVM", 1, 21);
        } finally {
            graphics.dispose();
        }

        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != 0) {
                    return;
                }
            }
        }
        throw new AssertionError("Text did not render any pixels");
    }

    private static void checkJpeg() throws Exception {
        var source = new BufferedImage(32, 16, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = source.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, 16, 16);
        } finally {
            graphics.dispose();
        }

        BufferedImage decoded = roundTrip(source, "jpeg");
        check(decoded.getRGB(4, 8) == Color.WHITE.getRGB() && decoded.getRGB(24, 8) == Color.BLACK.getRGB(),
                "JPEG round trip changed solid black or white");
    }

    private static BufferedImage roundTrip(BufferedImage source, String format) throws Exception {
        var output = new ByteArrayOutputStream();
        check(ImageIO.write(source, format, output), "Missing " + format + " writer");
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(output.toByteArray()));
        check(decoded != null && decoded.getWidth() == source.getWidth() && decoded.getHeight() == source.getHeight(),
                "Unexpected " + format + " dimensions");
        return decoded;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
