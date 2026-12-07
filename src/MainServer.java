package src;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.sql.*;
import java.util.*;

public class MainServer {
    private static final int PORT = 8080;

    public static void main(String[] args) throws IOException {
        Database.initDatabase();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);

        // 1. Static file handler to serve frontend (HTML, CSS, JS)
        server.createContext("/", new StaticFileHandler());

        // 2. REST API Endpoints
        server.createContext("/api/login", new LoginHandler());
        server.createContext("/api/dashboard", new DashboardHandler());
        server.createContext("/api/products", new ProductsHandler());
        server.createContext("/api/suppliers", new SuppliersHandler());
        server.createContext("/api/stock-in", new StockInHandler());
        server.createContext("/api/stock-out", new StockOutHandler());
        server.createContext("/api/transactions", new TransactionsHandler());
        server.createContext("/api/reports", new ReportsHandler());

        server.setExecutor(null);
        System.out.println("==================================================");
        System.out.println(" Warehouse Server running at: http://localhost:" + PORT);
        System.out.println("==================================================");
        server.start();
    }

    // --- Static File Handler (serves files from web/ folder) ---
    static class StaticFileHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) path = "/index.html";

            File file = new File("web" + path);
            if (!file.exists()) {
                String response = "404 Not Found";
                exchange.sendResponseHeaders(404, response.length());
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();
                return;
            }

            String contentType = "text/plain";
            if (path.endsWith(".html")) contentType = "text/html";
            else if (path.endsWith(".css")) contentType = "text/css";
            else if (path.endsWith(".js")) contentType = "application/javascript";

            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, file.length());
            Files.copy(file.toPath(), exchange.getResponseBody());
            exchange.getResponseBody().close();
        }
    }

    // --- JSON Helpers ---
    private static void sendJsonResponse(HttpExchange exchange, int statusCode, String json) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        byte[] bytes = json.getBytes("UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        OutputStream os = exchange.getResponseBody();
        os.write(bytes);
        os.close();
    }

    private static Map<String, String> parseJson(InputStream is) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);

        Map<String, String> map = new HashMap<>();
        String raw = sb.toString().trim();
        if (raw.startsWith("{") && raw.endsWith("}")) {
            raw = raw.substring(1, raw.length() - 1);
            String[] pairs = raw.split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)");
            for (String pair : pairs) {
                String[] kv = pair.split(":", 2);
                if (kv.length == 2) {
                    map.put(kv[0].trim().replace("\"", ""), kv[1].trim().replace("\"", ""));
                }
            }
        }
        return map;
    }

    // --- 1. Login Handler ---
    static class LoginHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                Map<String, String> b = parseJson(exchange.getRequestBody());
                String email = b.get("email");
                String password = b.get("password");

                try (Connection conn = Database.getConnection();
                     PreparedStatement ps = conn.prepareStatement("SELECT * FROM users WHERE email=? AND password=?")) {
                    ps.setString(1, email);
                    ps.setString(2, password);
                    ResultSet rs = ps.executeQuery();
                    if (rs.next()) {
                        String json = String.format("{\"success\":true,\"name\":\"%s\",\"role\":\"%s\"}",
                                rs.getString("name"), rs.getString("role"));
                        sendJsonResponse(exchange, 200, json);
                        return;
                    }
                } catch (SQLException e) {
                    e.printStackTrace();
                }
                sendJsonResponse(exchange, 401, "{\"success\":false,\"message\":\"Invalid email or password!\"}");
            }
        }
    }

    // --- 2. Dashboard Metrics Handler ---
    static class DashboardHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            try (Connection conn = Database.getConnection(); Statement stmt = conn.createStatement()) {
                ResultSet r1 = stmt.executeQuery("SELECT COUNT(*) as total_items, COALESCE(SUM(s.quantity), 0) as total_units FROM products p LEFT JOIN stock s ON p.productId = s.productId");
                int totalItems = r1.getInt("total_items");
                int totalUnits = r1.getInt("total_units");

                ResultSet r2 = stmt.executeQuery("SELECT COUNT(*) as low_stock FROM products p JOIN stock s ON p.productId = s.productId WHERE s.quantity <= p.minStock");
                int lowStock = r2.getInt("low_stock");

                ResultSet r3 = stmt.executeQuery("SELECT COUNT(*) as total_suppliers FROM suppliers");
                int totalSuppliers = r3.getInt("total_suppliers");

                String json = String.format("{\"totalItems\":%d,\"totalUnits\":%d,\"lowStock\":%d,\"totalSuppliers\":%d}",
                        totalItems, totalUnits, lowStock, totalSuppliers);
                sendJsonResponse(exchange, 200, json);
            } catch (SQLException e) {
                sendJsonResponse(exchange, 500, "{}");
            }
        }
    }

    // --- 3. Products Management Handler (Logs Opening Stock) ---
    static class ProductsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                try (Connection conn = Database.getConnection();
                     Statement stmt = conn.createStatement();
                     ResultSet rs = stmt.executeQuery("SELECT p.productId, p.name, p.category, p.unitPrice, p.minStock, " +
                             "COALESCE(s.quantity, 0) as quantity, COALESCE(s.location, 'Floor Shelf A') as location " +
                             "FROM products p LEFT JOIN stock s ON p.productId = s.productId ORDER BY p.productId DESC")) {
                    StringBuilder sb = new StringBuilder("[");
                    while (rs.next()) {
                        sb.append(String.format("{\"id\":%d,\"name\":\"%s\",\"category\":\"%s\",\"unitPrice\":%.2f,\"minStock\":%d,\"quantity\":%d,\"location\":\"%s\"},",
                                rs.getInt("productId"), rs.getString("name"), rs.getString("category"),
                                rs.getDouble("unitPrice"), rs.getInt("minStock"), rs.getInt("quantity"), rs.getString("location")));
                    }
                    if (sb.length() > 1) sb.deleteCharAt(sb.length() - 1);
                    sb.append("]");
                    sendJsonResponse(exchange, 200, sb.toString());
                } catch (SQLException e) {
                    sendJsonResponse(exchange, 500, "[]");
                }
            } else if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                Map<String, String> b = parseJson(exchange.getRequestBody());
                try (Connection conn = Database.getConnection()) {
                    conn.setAutoCommit(false);

                    // Insert Product
                    PreparedStatement ps1 = conn.prepareStatement(
                            "INSERT INTO products (name, category, unitPrice, minStock) VALUES (?, ?, ?, ?)",
                            Statement.RETURN_GENERATED_KEYS);
                    ps1.setString(1, b.get("name"));
                    ps1.setString(2, b.get("category"));
                    ps1.setDouble(3, Double.parseDouble(b.getOrDefault("unitPrice", "0.0")));
                    ps1.setInt(4, Integer.parseInt(b.getOrDefault("minStock", "5")));
                    ps1.executeUpdate();

                    ResultSet generatedKeys = ps1.getGeneratedKeys();
                    if (generatedKeys.next()) {
                        int productId = generatedKeys.getInt(1);
                        int initialQty = Integer.parseInt(b.getOrDefault("quantity", "0"));
                        String location = b.getOrDefault("location", "Floor Shelf A");

                        // Insert into Stock table
                        PreparedStatement ps2 = conn.prepareStatement("INSERT INTO stock (productId, quantity, location) VALUES (?, ?, ?)");
                        ps2.setInt(1, productId);
                        ps2.setInt(2, initialQty);
                        ps2.setString(3, location.isEmpty() ? "Floor Shelf A" : location);
                        ps2.executeUpdate();

                        // FIX: If initial quantity > 0, record Opening Stock transaction!
                        if (initialQty > 0) {
                            PreparedStatement tInit = conn.prepareStatement(
                                "INSERT INTO transactions (productId, productName, type, quantity, partnerName) VALUES (?, ?, 'STOCK_IN', ?, 'Opening Stock')"
                            );
                            tInit.setInt(1, productId);
                            tInit.setString(2, b.get("name"));
                            tInit.setInt(3, initialQty);
                            tInit.executeUpdate();
                        }
                    }
                    conn.commit();
                    sendJsonResponse(exchange, 201, "{\"success\":true}");
                } catch (Exception e) {
                    sendJsonResponse(exchange, 500, "{\"success\":false}");
                }
            }
        }
    }

    // --- 4. Suppliers Handler ---
    static class SuppliersHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                try (Connection conn = Database.getConnection();
                     ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM suppliers ORDER BY supplierId DESC")) {
                    StringBuilder sb = new StringBuilder("[");
                    while (rs.next()) {
                        sb.append(String.format("{\"id\":%d,\"name\":\"%s\",\"contact\":\"%s\"},",
                                rs.getInt("supplierId"), rs.getString("name"), rs.getString("contact")));
                    }
                    if (sb.length() > 1) sb.deleteCharAt(sb.length() - 1);
                    sb.append("]");
                    sendJsonResponse(exchange, 200, sb.toString());
                } catch (SQLException e) {
                    sendJsonResponse(exchange, 500, "[]");
                }
            } else if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                Map<String, String> b = parseJson(exchange.getRequestBody());
                try (Connection conn = Database.getConnection();
                     PreparedStatement ps = conn.prepareStatement("INSERT INTO suppliers (name, contact) VALUES (?, ?)")) {
                    ps.setString(1, b.get("name"));
                    ps.setString(2, b.get("contact"));
                    ps.executeUpdate();
                    sendJsonResponse(exchange, 201, "{\"success\":true}");
                } catch (Exception e) {
                    sendJsonResponse(exchange, 500, "{\"success\":false}");
                }
            }
        }
    }

    // --- 5. Stock-In Handler (Existing OR Direct New Product) ---
    static class StockInHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                Map<String, String> b = parseJson(exchange.getRequestBody());
                boolean isNew = "true".equalsIgnoreCase(b.get("isNewProduct"));
                int qty = Integer.parseInt(b.getOrDefault("quantity", "1"));
                String supplierName = b.getOrDefault("supplierName", "General Supplier");

                try (Connection conn = Database.getConnection()) {
                    conn.setAutoCommit(false);
                    int productId;
                    String pName;

                    if (isNew) {
                        pName = b.get("name");
                        String category = b.getOrDefault("category", "General");
                        double price = Double.parseDouble(b.getOrDefault("unitPrice", "0.0"));
                        int minStock = Integer.parseInt(b.getOrDefault("minStock", "5"));
                        String location = b.getOrDefault("location", "Floor Shelf A");

                        PreparedStatement pInsert = conn.prepareStatement(
                                "INSERT INTO products (name, category, unitPrice, minStock) VALUES (?, ?, ?, ?)",
                                Statement.RETURN_GENERATED_KEYS);
                        pInsert.setString(1, pName);
                        pInsert.setString(2, category);
                        pInsert.setDouble(3, price);
                        pInsert.setInt(4, minStock);
                        pInsert.executeUpdate();

                        ResultSet rsKeys = pInsert.getGeneratedKeys();
                        rsKeys.next();
                        productId = rsKeys.getInt(1);

                        PreparedStatement sInsert = conn.prepareStatement(
                                "INSERT INTO stock (productId, quantity, location) VALUES (?, ?, ?)");
                        sInsert.setInt(1, productId);
                        sInsert.setInt(2, qty);
                        sInsert.setString(3, location.isEmpty() ? "Floor Shelf A" : location);
                        sInsert.executeUpdate();
                    } else {
                        productId = Integer.parseInt(b.get("productId"));
                        PreparedStatement pStmt = conn.prepareStatement("SELECT name FROM products WHERE productId = ?");
                        pStmt.setInt(1, productId);
                        ResultSet rs = pStmt.executeQuery();
                        if (!rs.next()) {
                            conn.rollback();
                            sendJsonResponse(exchange, 404, "{\"message\":\"Product Not Found!\"}");
                            return;
                        }
                        pName = rs.getString("name");

                        PreparedStatement uStmt = conn.prepareStatement("UPDATE stock SET quantity = quantity + ? WHERE productId = ?");
                        uStmt.setInt(1, qty);
                        uStmt.setInt(2, productId);
                        uStmt.executeUpdate();
                    }

                    // Record transaction
                    PreparedStatement tStmt = conn.prepareStatement(
                            "INSERT INTO transactions (productId, productName, type, quantity, partnerName) VALUES (?, ?, 'STOCK_IN', ?, ?)");
                    tStmt.setInt(1, productId);
                    tStmt.setString(2, pName);
                    tStmt.setInt(3, qty);
                    tStmt.setString(4, supplierName);
                    tStmt.executeUpdate();

                    conn.commit();
                    sendJsonResponse(exchange, 200, "{\"success\":true}");
                } catch (Exception e) {
                    e.printStackTrace();
                    sendJsonResponse(exchange, 500, "{\"message\":\"Stock In Failed\"}");
                }
            }
        }
    }

    // --- 6. Stock-Out Handler ---
    static class StockOutHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                Map<String, String> b = parseJson(exchange.getRequestBody());
                int productId = Integer.parseInt(b.get("productId"));
                int qty = Integer.parseInt(b.get("quantity"));
                String customerName = b.get("customerName");

                try (Connection conn = Database.getConnection()) {
                    conn.setAutoCommit(false);

                    PreparedStatement sStmt = conn.prepareStatement(
                            "SELECT p.name, s.quantity FROM products p JOIN stock s ON p.productId = s.productId WHERE p.productId = ?");
                    sStmt.setInt(1, productId);
                    ResultSet rs = sStmt.executeQuery();
                    if (!rs.next()) {
                        conn.rollback();
                        sendJsonResponse(exchange, 404, "{\"message\":\"Product Not Found\"}");
                        return;
                    }

                    int currentQty = rs.getInt("quantity");
                    String pName = rs.getString("name");

                    if (currentQty < qty) {
                        conn.rollback();
                        sendJsonResponse(exchange, 400, "{\"message\":\"Insufficient Stock! Available units: " + currentQty + "\"}");
                        return;
                    }

                    PreparedStatement uStmt = conn.prepareStatement("UPDATE stock SET quantity = quantity - ? WHERE productId = ?");
                    uStmt.setInt(1, qty);
                    uStmt.setInt(2, productId);
                    uStmt.executeUpdate();

                    PreparedStatement tStmt = conn.prepareStatement(
                            "INSERT INTO transactions (productId, productName, type, quantity, partnerName) VALUES (?, ?, 'STOCK_OUT', ?, ?)");
                    tStmt.setInt(1, productId);
                    tStmt.setString(2, pName);
                    tStmt.setInt(3, qty);
                    tStmt.setString(4, customerName);
                    tStmt.executeUpdate();

                    conn.commit();
                    sendJsonResponse(exchange, 200, "{\"success\":true}");
                } catch (Exception e) {
                    sendJsonResponse(exchange, 500, "{\"message\":\"Stock Out Failed\"}");
                }
            }
        }
    }

    // --- 7. Transaction Log Handler ---
    static class TransactionsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            try (Connection conn = Database.getConnection();
                 ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM transactions ORDER BY transId DESC")) {
                StringBuilder sb = new StringBuilder("[");
                while (rs.next()) {
                    sb.append(String.format("{\"id\":%d,\"productName\":\"%s\",\"type\":\"%s\",\"quantity\":%d,\"partner\":\"%s\",\"date\":\"%s\"},",
                            rs.getInt("transId"), rs.getString("productName"), rs.getString("type"),
                            rs.getInt("quantity"), rs.getString("partnerName"), rs.getString("date")));
                }
                if (sb.length() > 1) sb.deleteCharAt(sb.length() - 1);
                sb.append("]");
                sendJsonResponse(exchange, 200, sb.toString());
            } catch (SQLException e) {
                sendJsonResponse(exchange, 500, "[]");
            }
        }
    }

    // --- 8. Reports Handler ---
    static class ReportsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            try (Connection conn = Database.getConnection(); Statement stmt = conn.createStatement()) {
                ResultSet rs = stmt.executeQuery(
                        "SELECT p.productId, p.name, p.category, p.unitPrice, s.quantity, s.location, (p.unitPrice * s.quantity) as totalValuation " +
                        "FROM products p JOIN stock s ON p.productId = s.productId");

                StringBuilder sb = new StringBuilder("[");
                while (rs.next()) {
                    sb.append(String.format("{\"id\":%d,\"name\":\"%s\",\"category\":\"%s\",\"unitPrice\":%.2f,\"quantity\":%d,\"location\":\"%s\",\"valuation\":%.2f},",
                            rs.getInt("productId"), rs.getString("name"), rs.getString("category"),
                            rs.getDouble("unitPrice"), rs.getInt("quantity"), rs.getString("location"), rs.getDouble("totalValuation")));
                }
                if (sb.length() > 1) sb.deleteCharAt(sb.length() - 1);
                sb.append("]");
                sendJsonResponse(exchange, 200, sb.toString());
            } catch (SQLException e) {
                sendJsonResponse(exchange, 500, "[]");
            }
        }
    }
}