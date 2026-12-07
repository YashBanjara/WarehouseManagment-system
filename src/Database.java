package src;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class Database {
    private static final String DB_URL = "jdbc:sqlite:warehouse.db";

    static {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            System.err.println("Driver Class Not Found! Check lib/ folder.");
        }
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    public static void initDatabase() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {

            // 1. Users Table (Matches UML: userId, name, email, password, role)
            stmt.execute("CREATE TABLE IF NOT EXISTS users (" +
                    "userId INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "name TEXT NOT NULL," +
                    "email TEXT UNIQUE NOT NULL," +
                    "password TEXT NOT NULL," +
                    "role TEXT NOT NULL)"); // 'MANAGER' or 'STAFF'

            // 2. Products Table (Matches UML: productId, name, category, unitPrice)
            stmt.execute("CREATE TABLE IF NOT EXISTS products (" +
                    "productId INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "name TEXT NOT NULL," +
                    "category TEXT NOT NULL," +
                    "unitPrice REAL DEFAULT 0.0," +
                    "minStock INTEGER DEFAULT 5)");

            // 3. Stock Table (Matches UML/ER: stockId, productId, quantity, location)
            stmt.execute("CREATE TABLE IF NOT EXISTS stock (" +
                    "stockId INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "productId INTEGER UNIQUE NOT NULL," +
                    "quantity INTEGER DEFAULT 0," +
                    "location TEXT DEFAULT 'Warehouse Floor'," +
                    "FOREIGN KEY(productId) REFERENCES products(productId))");

            // 4. Suppliers Table (Matches UML/ER: supplierId, name, contact)
            stmt.execute("CREATE TABLE IF NOT EXISTS suppliers (" +
                    "supplierId INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "name TEXT NOT NULL," +
                    "contact TEXT NOT NULL)");

            // 5. Transactions Table (Matches UML/ER: transId, stockId, supplierId, type, quantity, date)
            stmt.execute("CREATE TABLE IF NOT EXISTS transactions (" +
                    "transId INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "productId INTEGER NOT NULL," +
                    "productName TEXT NOT NULL," +
                    "type TEXT NOT NULL," +         // 'STOCK_IN' or 'STOCK_OUT'
                    "quantity INTEGER NOT NULL," +
                    "partnerName TEXT," +          // Supplier / Customer name
                    "date DATETIME DEFAULT CURRENT_TIMESTAMP)");

            // Insert default accounts matching DFD / UML (Manager & Staff)
            stmt.execute("INSERT OR IGNORE INTO users (userId, name, email, password, role) " +
                    "VALUES (1, 'Admin Manager', 'manager@warehouse.com', 'admin123', 'MANAGER')");
            stmt.execute("INSERT OR IGNORE INTO users (userId, name, email, password, role) " +
                    "VALUES (2, 'Staff Member', 'staff@warehouse.com', 'staff123', 'STAFF')");

            System.out.println("SUCCESS: Database schema aligned with diagrams!");

        } catch (SQLException e) {
            System.err.println("Database Error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        initDatabase();
    }
}