package io.github.docweavekit.pdf;

import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;

/** Run from the project root, then request http://127.0.0.1:8080/report. */
public final class HttpExample {
    public static void main(String[] args) throws IOException {
        HttpServer server = server(8080);
        server.start();
    }

    static HttpServer server(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext(
                "/report",
                exchange -> {
                    exchange.getResponseHeaders().set("Content-Type", "application/pdf");
                    exchange.getResponseHeaders()
                            .set("Content-Disposition", "inline; filename=\"review.pdf\"");
                    exchange.sendResponseHeaders(200, 0);
                    try (OutputStream response = exchange.getResponseBody();
                            PdfWeave pdf = PdfWeave.open(response)) {
                        AnnualReport.write(pdf);
                    } finally {
                        exchange.close();
                    }
                });
        return server;
    }
}
