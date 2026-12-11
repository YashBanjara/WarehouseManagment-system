# 📦 Warehouse Stock Management System

A web-based warehouse management application developed using pure Core Java (built-in HTTP Server), JDBC, SQLite, and vanilla HTML5, CSS3, and JavaScript.

## 🚀 Key Features
- **Role-Based Access Control (RBAC):** Distinct dashboards and permissions for Warehouse Manager and Warehouse Staff.
- **Product & Stock Tracking:** Real-time stock levels with shelf/bin location tracking.
- **Stock-In & Stock-Out:** Increment inventory or dispatch goods with automatic negative-stock prevention.
- **Low-Stock Alert System:** Automated warnings when items drop below minimum threshold.
- **Valuation & Audit Reports:** Real-time financial inventory valuation (`Unit Price × Quantity`).
- **Transaction History:** Audit log of all stock movements.

## 🛠️ Technology Stack
- **Backend:** Core Java (`com.sun.net.httpserver.HttpServer`)
- **Database:** SQLite 3 via JDBC (`sqlite-jdbc.jar`)
- **Frontend:** HTML5, CSS3, Vanilla JavaScript (ES6+ Fetch API)
- **Frameworks:** None (Pure zero-framework architecture)

##Passwords
For manager dashboard username manager@warehouse.com password admin123
for staff dashboard username staff@warehouse.com password staff123

## 💻 How to Run Locally

1. **Clone the repository:**
   ```bash
   git clone https://github.com/<YOUR-USERNAME>/warehouse-system.git
   cd warehouse-system
