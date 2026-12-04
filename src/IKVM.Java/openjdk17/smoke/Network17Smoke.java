import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.Arrays;

public final class Network17Smoke {
    private static final int TIMEOUT = 5000;

    public static void main(String[] args) throws Exception {
        InetAddress[] localhost = InetAddress.getAllByName("localhost");
        check(localhost.length > 0 && Arrays.stream(localhost).allMatch(InetAddress::isLoopbackAddress),
                "localhost did not resolve to loopback");

        InetAddress ipv4 = InetAddress.getByName("127.0.0.1");
        check(ipv4 instanceof Inet4Address && ipv4.isLoopbackAddress(), "Unexpected IPv4 loopback address");
        InetAddress ipv6 = InetAddress.getByName("::1");
        check(ipv6 instanceof Inet6Address && ipv6.isLoopbackAddress(), "Unexpected IPv6 loopback address");
        check(NetworkInterface.getByInetAddress(ipv4) != null, "IPv4 loopback interface is missing");
        checkTcp(ipv4);
        checkUdp(ipv4);
        checkSelector(ipv4);
        System.out.println("Java 17 loopback resolution, interface lookup, TCP, UDP, and NIO selector OK");
    }

    private static void checkTcp(InetAddress address) throws Exception {
        try (var listener = new ServerSocket(0, 1, address); var client = new Socket()) {
            listener.setSoTimeout(TIMEOUT);
            client.connect(listener.getLocalSocketAddress(), TIMEOUT);
            try (var accepted = listener.accept()) {
                accepted.setSoTimeout(TIMEOUT);
                client.getOutputStream().write(123);
                check(accepted.getInputStream().read() == 123, "Unexpected TCP loopback payload");
            }
        }
    }

    private static void checkUdp(InetAddress address) throws Exception {
        var loopback = new InetSocketAddress(address, 0);
        try (var receiver = new DatagramSocket(loopback); var sender = new DatagramSocket(loopback)) {
            receiver.setSoTimeout(TIMEOUT);
            byte[] expected = {10, 20, 30};
            sender.send(new DatagramPacket(expected, expected.length, receiver.getLocalSocketAddress()));
            var received = new DatagramPacket(new byte[expected.length + 1], expected.length + 1);
            receiver.receive(received);
            check(received.getLength() == expected.length
                    && Arrays.equals(expected, Arrays.copyOf(received.getData(), received.getLength())),
                    "Unexpected UDP loopback payload");
        }
    }

    private static void checkSelector(InetAddress address) throws Exception {
        try (var selector = Selector.open(); var listener = ServerSocketChannel.open()) {
            listener.bind(new InetSocketAddress(address, 0));
            listener.configureBlocking(false);
            SelectionKey key = listener.register(selector, SelectionKey.OP_ACCEPT);
            try (var client = SocketChannel.open()) {
                client.socket().connect(listener.getLocalAddress(), TIMEOUT);
                check(selector.select(TIMEOUT) == 1 && selector.selectedKeys().contains(key) && key.isAcceptable(),
                        "Selector did not report a ready loopback connection");
                try (var accepted = listener.accept()) {
                    check(accepted != null && accepted.isConnected(), "Socket channel did not accept the connection");
                }
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
