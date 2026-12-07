let allProducts = [];
let currentUser = null;

function switchTab(tabId) {
    document.querySelectorAll('.tab-pane').forEach(el => el.classList.remove('active'));
    document.querySelectorAll('.nav-btn').forEach(el => el.classList.remove('active'));
    
    const selectedTab = document.getElementById(`tab-${tabId}`);
    if (selectedTab) selectedTab.classList.add('active');

    const buttons = document.querySelectorAll('.nav-btn');
    buttons.forEach(btn => {
        if (btn.getAttribute('onclick') && btn.getAttribute('onclick').includes(tabId)) {
            btn.classList.add('active');
        }
    });

    if (tabId === 'dashboard') loadDashboard();
    if (tabId === 'products') loadProducts();
    if (tabId === 'stock-in' || tabId === 'stock-out') populateDropdowns();
    if (tabId === 'suppliers') loadSuppliers();
    if (tabId === 'reports') loadReport();
    if (tabId === 'history') loadHistory();
}

// --- Direct Click to View Low Stock Items ---
async function viewLowStockItems() {
    switchTab('products');
    await loadProducts();
    const lowStockOnly = allProducts.filter(p => p.quantity <= p.minStock);
    renderProducts(lowStockOnly);
    document.getElementById('product-search').value = "Low Stock Filter";
}

// --- Toggle Stock In Modes ---
function toggleStockInMode(mode) {
    const existingBox = document.getElementById('stock-in-existing-box');
    const newBox = document.getElementById('stock-in-new-box');
    const btnExist = document.getElementById('toggle-existing-btn');
    const btnNew = document.getElementById('toggle-new-btn');

    if (mode === 'existing') {
        existingBox.style.display = 'block';
        newBox.style.display = 'none';
        btnExist.classList.add('active');
        btnNew.classList.remove('active');
    } else {
        existingBox.style.display = 'none';
        newBox.style.display = 'block';
        btnNew.classList.add('active');
        btnExist.classList.remove('active');
    }
}

// --- 1. Login ---
document.getElementById('login-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const emailElem = document.getElementById('login-email');
    const passElem = document.getElementById('login-password');

    try {
        const res = await fetch('/api/login', {
            method: 'POST',
            body: JSON.stringify({ email: emailElem.value.trim(), password: passElem.value.trim() })
        });
        const data = await res.json();

        if (data.success) {
            currentUser = data;
            document.getElementById('login-container').style.display = 'none';
            document.getElementById('app-container').style.display = 'flex';
            
            document.getElementById('user-display-name').innerText = data.name;
            document.getElementById('user-display-role').innerText = data.role === 'MANAGER' ? '👔 Warehouse Manager' : '👷 Warehouse Staff';

            const reportsNav = document.getElementById('nav-reports');
            if (reportsNav) {
                reportsNav.style.display = (data.role === 'MANAGER') ? 'block' : 'none';
            }

            loadDashboard();
        } else {
            document.getElementById('login-error').innerText = data.message || 'Invalid email or password';
        }
    } catch (err) {
        document.getElementById('login-error').innerText = 'Could not reach server. Is Java running?';
    }
});

function logout() {
    location.reload();
}

// --- 2. Dashboard ---
async function loadDashboard() {
    const res = await fetch('/api/dashboard');
    const data = await res.json();
    document.getElementById('stat-products').innerText = data.totalItems || 0;
    document.getElementById('stat-units').innerText = data.totalUnits || 0;
    document.getElementById('stat-low-stock').innerText = data.lowStock || 0;
    document.getElementById('stat-suppliers').innerText = data.totalSuppliers || 0;
}

// --- 3. Products ---
async function loadProducts() {
    const res = await fetch('/api/products');
    allProducts = await res.json();
    renderProducts(allProducts);
}

function renderProducts(products) {
    const tbody = document.getElementById('products-table-body');
    tbody.innerHTML = '';

    if (products.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" style="text-align:center; padding: 20px;">No matching products found.</td></tr>';
        return;
    }

    products.forEach(p => {
        const isLow = p.quantity <= p.minStock;
        tbody.innerHTML += `
            <tr>
                <td>${p.id}</td>
                <td><strong>${p.name}</strong></td>
                <td>${p.category}</td>
                <td>₹ ${p.unitPrice.toFixed(2)}</td>
                <td><strong>${p.quantity}</strong></td>
                <td>📍 <em>${p.location}</em></td>
                <td>
                    <span class="badge ${isLow ? 'low-stock' : 'in-stock'}">
                        ${isLow ? '⚠️ Low Stock' : '✔️ In Stock'}
                    </span>
                </td>
            </tr>
        `;
    });
}

function filterProducts() {
    const q = document.getElementById('product-search').value.toLowerCase();
    const filtered = allProducts.filter(p => 
        p.name.toLowerCase().includes(q) || 
        p.category.toLowerCase().includes(q) || 
        p.location.toLowerCase().includes(q)
    );
    renderProducts(filtered);
}

document.getElementById('product-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    await fetch('/api/products', {
        method: 'POST',
        body: JSON.stringify({
            name: document.getElementById('p-name').value,
            category: document.getElementById('p-category').value,
            unitPrice: document.getElementById('p-price').value,
            quantity: document.getElementById('p-qty').value,
            minStock: document.getElementById('p-min').value,
            location: document.getElementById('p-loc').value
        })
    });
    alert('Product added successfully to inventory!');
    e.target.reset();
    document.getElementById('p-loc').value = "Rack A-1";
    loadProducts();
});

// --- 4. Populate Dropdowns ---
async function populateDropdowns() {
    const [prodRes, suppRes] = await Promise.all([
        fetch('/api/products'),
        fetch('/api/suppliers')
    ]);

    const products = await prodRes.json();
    const suppliers = await suppRes.json();

    const pOptions = products.length > 0
        ? products.map(p => `<option value="${p.id}">${p.name} (Current: ${p.quantity} units | Loc: ${p.location})</option>`).join('')
        : '<option value="">No products available. Use Option 2 to add directly!</option>';

    document.getElementById('stock-in-product').innerHTML = pOptions;
    document.getElementById('stock-out-product').innerHTML = pOptions;

    const sOptions = suppliers.length > 0
        ? suppliers.map(s => `<option value="${s.name}">${s.name}</option>`).join('')
        : '<option value="Standard Supplier">Standard Supplier</option>';

    document.getElementById('stock-in-supplier').innerHTML = sOptions;
    document.getElementById('sin-supplier').innerHTML = sOptions;
}

// Option 1: Existing Product Stock In
document.getElementById('stock-in-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const res = await fetch('/api/stock-in', {
        method: 'POST',
        body: JSON.stringify({
            isNewProduct: "false",
            productId: document.getElementById('stock-in-product').value,
            quantity: document.getElementById('stock-in-qty').value,
            supplierName: document.getElementById('stock-in-supplier').value
        })
    });
    if (res.ok) {
        alert('Stock-In recorded successfully!');
        e.target.reset();
        populateDropdowns();
    }
});

// Option 2: Direct Receive Brand New Item
document.getElementById('stock-in-direct-new-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const res = await fetch('/api/stock-in', {
        method: 'POST',
        body: JSON.stringify({
            isNewProduct: "true",
            name: document.getElementById('sin-name').value,
            category: document.getElementById('sin-category').value,
            unitPrice: document.getElementById('sin-price').value,
            quantity: document.getElementById('sin-qty').value,
            minStock: document.getElementById('sin-min').value,
            location: document.getElementById('sin-loc').value,
            supplierName: document.getElementById('sin-supplier').value
        })
    });
    if (res.ok) {
        alert('Brand new item received & recorded into inventory in one step!');
        e.target.reset();
        document.getElementById('sin-loc').value = "Floor Shelf A";
        populateDropdowns();
    }
});

// --- 5. Stock Out ---
document.getElementById('stock-out-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const res = await fetch('/api/stock-out', {
        method: 'POST',
        body: JSON.stringify({
            productId: document.getElementById('stock-out-product').value,
            quantity: document.getElementById('stock-out-qty').value,
            customerName: document.getElementById('stock-out-customer').value
        })
    });
    const data = await res.json();
    if (res.ok) {
        alert('Stock-Out issued successfully!');
        e.target.reset();
        populateDropdowns();
    } else {
        alert('Error: ' + data.message);
    }
});

// --- 6. Suppliers ---
async function loadSuppliers() {
    const res = await fetch('/api/suppliers');
    const list = await res.json();
    const tbody = document.getElementById('suppliers-table-body');
    if (list.length === 0) {
        tbody.innerHTML = '<tr><td colspan="3" style="text-align:center; padding: 15px;">No suppliers registered yet.</td></tr>';
        return;
    }
    tbody.innerHTML = list.map(s => `<tr><td>${s.id}</td><td><strong>${s.name}</strong></td><td>${s.contact}</td></tr>`).join('');
}

document.getElementById('supplier-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    await fetch('/api/suppliers', {
        method: 'POST',
        body: JSON.stringify({
            name: document.getElementById('s-name').value,
            contact: document.getElementById('s-contact').value
        })
    });
    alert('Supplier added successfully!');
    e.target.reset();
    loadSuppliers();
});

// --- 7. Reports ---
async function loadReport() {
    const res = await fetch('/api/reports');
    const list = await res.json();
    const tbody = document.getElementById('reports-table-body');
    if (list.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" style="text-align:center; padding: 15px;">No inventory data available for reports.</td></tr>';
        return;
    }
    tbody.innerHTML = list.map(r => `
        <tr>
            <td>${r.id}</td>
            <td><strong>${r.name}</strong></td>
            <td>${r.category}</td>
            <td>📍 ${r.location}</td>
<td>RP ${r.unitPrice.toFixed(2)}</td>
<td>${r.quantity}</td>
<td><strong> ₹  ${r.valuation.toFixed(2)}</strong></td>
        </tr>
    `).join('');
}

// --- 8. History Log ---
async function loadHistory() {
    const res = await fetch('/api/transactions');
    const list = await res.json();
    const tbody = document.getElementById('history-table-body');
    if (list.length === 0) {
        tbody.innerHTML = '<tr><td colspan="6" style="text-align:center; padding: 15px;">No transactions logged yet.</td></tr>';
        return;
    }
    tbody.innerHTML = list.map(t => `
        <tr>
            <td>${t.id}</td>
            <td><strong>${t.productName}</strong></td>
            <td><span class="badge ${t.type === 'STOCK_IN' ? 'in-stock' : 'low-stock'}">${t.type}</span></td>
            <td>${t.quantity}</td>
            <td>${t.partner}</td>
            <td>${t.date}</td>
        </tr>
    `).join('');
}