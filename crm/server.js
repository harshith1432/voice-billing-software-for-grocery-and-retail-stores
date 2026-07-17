const express = require('express');
const cors = require('cors');
const path = require('path');

const app = express();
const PORT = 3000;

app.use(cors());
app.use(express.json());
app.use(express.static(path.join(__dirname, 'public')));

// In-memory data store with beautiful, professional mock records preloaded
let settings = {
  voiceSensitivity: 0.9,
  feedbackSmsEnabled: true,
  loyaltyPointsMultiplier: 1.5,
  maxKhataLimit: 7500,
  digitalReceiptOnly: false,
  festivalDiscountEnabled: true,
  voiceCommandsActive: true,
  appTheme: "dark",
  merchantName: "Vani Kirana & Provisions"
};

let sessions = [
  { id: "SESS-101", cashierName: "Raghavan K.", device: "Terminal BLR-A1 (Tablet)", status: "Active", lastActivity: "Just Now", loginTime: "08:30 AM" },
  { id: "SESS-102", cashierName: "Amrita Sharma", device: "Handheld MYS-B1 (POS Device)", status: "Active", lastActivity: "2 mins ago", loginTime: "09:00 AM" }
];

let products = [
  { id: 1, name: "Sugar (Chini)", category: "Grocery", price: 45.0, unit: "kg", stock: 184.0, gstRate: 0.05 },
  { id: 2, name: "Basmati Rice", category: "Grocery", price: 95.0, unit: "kg", stock: 112.0, gstRate: 0.05 },
  { id: 3, name: "Wheat Flour (Aata)", category: "Grocery", price: 45.0, unit: "kg", stock: 245.0, gstRate: 0.05 },
  { id: 4, name: "Fresh Milk", category: "Dairy", price: 56.0, unit: "litre", stock: 18.0, gstRate: 0.05 },
  { id: 5, name: "Amul Butter", category: "Dairy", price: 120.0, unit: "pack", stock: 32.0, gstRate: 0.12 },
  { id: 6, name: "Organic Tomato", category: "Vegetables", price: 50.0, unit: "kg", stock: 64.0, gstRate: 0.05 },
  { id: 7, name: "Red Onions", category: "Vegetables", price: 40.0, unit: "kg", stock: 95.0, gstRate: 0.05 },
  { id: 8, name: "Potatoes (Aloo)", category: "Vegetables", price: 30.0, unit: "kg", stock: 140.0, gstRate: 0.05 },
  { id: 9, name: "Premium Apples", category: "Fruits", price: 180.0, unit: "kg", stock: 45.0, gstRate: 0.05 },
  { id: 10, name: "Sweet Bananas", category: "Fruits", price: 60.0, unit: "dozen", stock: 19.0, gstRate: 0.05 },
  { id: 11, name: "Whole Wheat Bread", category: "Bakery", price: 35.0, unit: "piece", stock: 22.0, gstRate: 0.05 },
  { id: 12, name: "Chocolate Biscuits", category: "Bakery", price: 25.0, unit: "pack", stock: 85.0, gstRate: 0.18 }
];

let bills = [
  {
    id: 10001,
    billNumber: "BILL-290192",
    customerName: "Ramesh Kumar",
    customerPhone: "9845012345",
    date: Date.now() - 4 * 60 * 60 * 1000, // 4 hours ago
    subtotal: 335.0,
    discount: 15.0,
    tax: 17.5,
    total: 337.5,
    paymentMode: "UPI",
    cashierName: "Raghavan K.",
    items: [
      { productId: 1, productName: "Sugar (Chini)", quantity: 2.0, price: 45.0, unit: "kg", tax: 4.5, total: 94.5 },
      { productId: 2, productName: "Basmati Rice", quantity: 1.0, price: 95.0, unit: "kg", tax: 4.75, total: 99.75 },
      { productId: 5, productName: "Amul Butter", quantity: 1.0, price: 120.0, unit: "pack", tax: 14.4, total: 134.4 }
    ]
  },
  {
    id: 10002,
    billNumber: "BILL-290195",
    customerName: "Ananya Hegde",
    customerPhone: "8123456789",
    date: Date.now() - 2 * 60 * 60 * 1000, // 2 hours ago
    subtotal: 185.0,
    discount: 0.0,
    tax: 9.25,
    total: 194.25,
    paymentMode: "Cash",
    cashierName: "Amrita Sharma",
    items: [
      { productId: 4, productName: "Fresh Milk", quantity: 2.0, price: 56.0, unit: "litre", tax: 5.6, total: 117.6 },
      { productId: 11, productName: "Whole Wheat Bread", quantity: 1.0, price: 35.0, unit: "piece", tax: 1.75, total: 36.75 },
      { productId: 12, productName: "Chocolate Biscuits", quantity: 1.0, price: 25.0, unit: "pack", tax: 4.5, total: 29.5 }
    ]
  },
  {
    id: 10003,
    billNumber: "BILL-290199",
    customerName: "Siddharth Rao",
    customerPhone: "9008811223",
    date: Date.now() - 45 * 60 * 1000, // 45 mins ago
    subtotal: 510.0,
    discount: 25.0,
    tax: 25.5,
    total: 510.5,
    paymentMode: "UPI",
    cashierName: "Raghavan K.",
    items: [
      { productId: 2, productName: "Basmati Rice", quantity: 3.0, price: 95.0, unit: "kg", tax: 14.25, total: 299.25 },
      { productId: 9, productName: "Premium Apples", quantity: 1.0, price: 180.0, unit: "kg", tax: 9.0, total: 189.0 },
      { productId: 8, productName: "Potatoes (Aloo)", quantity: 1.0, price: 30.0, unit: "kg", tax: 1.5, total: 31.5 }
    ]
  }
];

// API Endpoints

// 1. Get dashboard summary metrics
app.get('/api/dashboard', (req, res) => {
  const totalSales = bills.reduce((acc, bill) => acc + bill.total, 0);
  const totalBills = bills.length;
  const avgBillValue = totalBills > 0 ? totalSales / totalBills : 0;
  const activeSessions = sessions.length;

  // Calculate category distribution
  const categorySales = {};
  bills.forEach(bill => {
    bill.items.forEach(item => {
      const prod = products.find(p => p.id === item.productId || p.name === item.productName);
      const cat = prod ? prod.category : "General";
      categorySales[cat] = (categorySales[cat] || 0) + item.total;
    });
  });

  // Calculate recent transactions
  const recentBills = [...bills].sort((a, b) => b.date - a.date).slice(0, 5);

  res.json({
    metrics: {
      totalSales: parseFloat(totalSales.toFixed(2)),
      totalBills,
      avgBillValue: parseFloat(avgBillValue.toFixed(2)),
      activeSessions
    },
    categorySales,
    recentBills,
    totalProducts: products.length
  });
});

// 2. Get all transactions (bills)
app.get('/api/bills', (req, res) => {
  res.json(bills.sort((a, b) => b.date - a.date));
});

// 3. Get all products and current stock levels
app.get('/api/products', (req, res) => {
  res.json(products);
});

// 4. Receive single bill sync from Android App
app.post('/api/sync/bill', (req, res) => {
  const incomingBill = req.body;
  if (!incomingBill || !incomingBill.billNumber) {
    return res.status(400).json({ error: "Invalid bill payload" });
  }

  // Check if bill already exists to prevent duplicates
  const existingIndex = bills.findIndex(b => b.billNumber === incomingBill.billNumber);
  const formattedBill = {
    id: incomingBill.id || Date.now(),
    billNumber: incomingBill.billNumber,
    customerName: incomingBill.customerName || "Walk-in Customer",
    customerPhone: incomingBill.customerPhone || "N/A",
    date: incomingBill.date || Date.now(),
    subtotal: incomingBill.subtotal || incomingBill.total || 0,
    discount: incomingBill.discount || 0,
    tax: incomingBill.tax || 0,
    total: incomingBill.total || 0,
    paymentMode: incomingBill.paymentMode || "Cash",
    cashierName: incomingBill.cashierName || "Terminal Sync",
    items: incomingBill.items || []
  };

  if (existingIndex !== -1) {
    bills[existingIndex] = formattedBill;
  } else {
    bills.push(formattedBill);
  }

  // Automatically adjust stock levels in memory
  formattedBill.items.forEach(item => {
    const prod = products.find(p => p.id === item.productId || p.name === item.productName);
    if (prod) {
      prod.stock = Math.max(0, prod.stock - item.quantity);
    }
  });

  res.json({ success: true, message: `Bill ${formattedBill.billNumber} synchronized successfully` });
});

// 5. Get current system features / settings
app.get('/api/settings', (req, res) => {
  res.json(settings);
});

// 6. Save settings from CRM Control Panel
app.post('/api/settings', (req, res) => {
  settings = { ...settings, ...req.body };
  res.json({ success: true, settings });
});

// 7. Get active cashier sessions
app.get('/api/sessions', (req, res) => {
  res.json(sessions);
});

// 8. Register or update a session from Android terminal
app.post('/api/sync/session', (req, res) => {
  const { id, cashierName, device, status } = req.body;
  if (!cashierName) {
    return res.status(400).json({ error: "Cashier name required" });
  }

  const sessId = id || `SESS-${Date.now().toString().takeLast(4)}`;
  const existingIdx = sessions.findIndex(s => s.id === sessId || s.cashierName === cashierName);

  const formattedSession = {
    id: sessId,
    cashierName,
    device: device || "Mobile POS Client",
    status: status || "Active",
    lastActivity: "Just Now",
    loginTime: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
  };

  if (existingIdx !== -1) {
    sessions[existingIdx] = formattedSession;
  } else {
    sessions.push(formattedSession);
  }

  res.json({ success: true, session: formattedSession });
});

// Serve frontend SPA for all other requests
app.get('*', (req, res) => {
  res.sendFile(path.join(__dirname, 'public', 'index.html'));
});

app.listen(PORT, '0.0.0.0', () => {
  console.log(`Vani POS CRM Web Service is listening on port ${PORT}`);
});
