package openmsme.tds.app;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Clock;

/**
 * Form 16 &amp; 24Q/26Q TDS Return Prep: keeps the salary and vendor deduction
 * register and the challans paid against it, reconciles the two challan by
 * challan, computes the interest and late fee the figures imply (s.398 and s.427,
 * formerly s.201(1A) and s.234E), and works out the computation in Form 130
 * (Form 16 up to FY 2025-26) for each employee. Prepares Forms 138 and 140 from
 * April 2026, 24Q and 26Q for earlier quarters. Serves a small web
 * interface on the loopback address and keeps everything in one JSON file.
 * Makes no outbound network connection.
 *
 * <pre>java -jar form-16-24q-26q-tds-return.jar [-addr 127.0.0.1:8080] [-data ./form-16-24q-26q-tds-return-data.json]</pre>
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        String addr = "127.0.0.1:8080";
        String data = "./form-16-24q-26q-tds-return-data.json";
        for (int i = 0; i < args.length; i++) {
            String a = args[i].replaceFirst("^--", "-");
            if ((a.equals("-addr") || a.equals("-data")) && i + 1 < args.length) {
                if (a.equals("-addr")) {
                    addr = args[++i];
                } else {
                    data = args[++i];
                }
            } else if (a.equals("-h") || a.equals("-help")) {
                System.out.println("usage: java -jar form-16-24q-26q-tds-return.jar"
                        + " [-addr host:port] [-data file.json]");
                return;
            } else {
                System.err.println("unknown argument " + args[i] + " (try -help)");
                System.exit(2);
            }
        }
        try {
            int colon = addr.lastIndexOf(':');
            if (colon < 0) {
                throw new IllegalArgumentException("-addr must be host:port, e.g. 127.0.0.1:8080");
            }
            InetSocketAddress socket = new InetSocketAddress(addr.substring(0, colon),
                    Integer.parseInt(addr.substring(colon + 1)));
            Store store = Store.open(Path.of(data));
            Server server = new Server(store, Clock.systemDefaultZone(), socket);
            server.start();
            InetSocketAddress bound = server.address();
            System.out.println("Form 16 & 24Q/26Q TDS Return Prep");
            System.out.println("  open      http://" + bound.getHostString() + ":" + bound.getPort() + "/");
            System.out.println("  data file " + store.path());
            System.out.println("  offline   nothing is sent anywhere; stop with Ctrl-C");
            System.out.println("  check     every rate, slab and due date is a parameter you must verify");
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("form-16-24q-26q-tds-return: " + e.getMessage());
            System.exit(1);
        }
    }
}
