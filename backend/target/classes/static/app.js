const API_BASE = "";
const STORAGE_KEY = "smartwallet.basic";
const THEME_STORAGE_KEY = "smartwallet.theme";
const i18n = window.SmartWalletI18n;
const currency = new Intl.NumberFormat("en-IN", {
  style: "currency",
  currency: "INR",
  maximumFractionDigits: 2
});
const categoryThemes = {
  food: { icon: "fa-utensils", color: "#f4a261", surface: "#fff1e5" },
  travel: { icon: "fa-plane", color: "#58a6d8", surface: "#e6f4fb" },
  transport: { icon: "fa-bus", color: "#58a6d8", surface: "#e6f4fb" },
  rent: { icon: "fa-house", color: "#9b82d4", surface: "#f0eafa" },
  shopping: { icon: "fa-bag-shopping", color: "#d47ba6", surface: "#faeaf2" },
  utilities: { icon: "fa-bolt", color: "#d7a747", surface: "#fbf3dc" },
  electricity: { icon: "fa-bolt", color: "#d7a747", surface: "#fbf3dc" },
  health: { icon: "fa-heart-pulse", color: "#56aa87", surface: "#e5f4ec" },
  medical: { icon: "fa-heart-pulse", color: "#56aa87", surface: "#e5f4ec" },
  education: { icon: "fa-book-open", color: "#748fd0", surface: "#e9effb" },
  entertainment: { icon: "fa-film", color: "#be83c8", surface: "#f5eafa" },
  salary: { icon: "fa-wallet", color: "#38a878", surface: "#e4f4eb" },
  savings: { icon: "fa-piggy-bank", color: "#43aab1", surface: "#e4f4f3" },
  other: { icon: "fa-ellipsis", color: "#87958c", surface: "#edf0ed" },
  others: { icon: "fa-ellipsis", color: "#87958c", surface: "#edf0ed" }
};
const defaultCategoryTheme = categoryThemes.other;
const doughnutCenterLabel = {
  id: "smartwallet-doughnut-center",
  afterDraw(chart) {
    const values = chart.data.datasets[0].data;
    const total = values.reduce((sum, value) => sum + Number(value), 0);
    const { ctx, chartArea } = chart;
    if (!chartArea) {
      return;
    }
    const x = (chartArea.left + chartArea.right) / 2;
    const y = (chartArea.top + chartArea.bottom) / 2;
    const chartText = getComputedStyle(document.documentElement)
      .getPropertyValue("--chart-text").trim() || "#a0aca3";
    ctx.save();
    ctx.textAlign = "center";
    ctx.fillStyle = chartText;
    ctx.font = "500 10px 'DM Sans', sans-serif";
    ctx.fillText(i18n.t("TOTAL SPENT"), x, y - 8);
    ctx.fillStyle = getComputedStyle(document.documentElement)
      .getPropertyValue("--text").trim() || "#edf2ee";
    ctx.font = "700 14px 'Manrope', sans-serif";
    ctx.fillText(currency.format(total), x, y + 13);
    ctx.restore();
  }
};

const authScreen = document.querySelector("#auth-screen");
const appShell = document.querySelector("#app-shell");
const authForm = document.querySelector("#auth-form");
const authMessage = document.querySelector("#auth-message");
const authTitle = document.querySelector("#auth-title");
const authDescription = document.querySelector("#auth-description");
const authSubmit = document.querySelector("#auth-submit");
const authSwitch = document.querySelector("#auth-switch");
const authSwitchLabel = document.querySelector("#auth-switch-label");
const authPassword = document.querySelector("#auth-password");
const authConnectionNotice = document.querySelector("#auth-connection-notice");
const authConnectionMessage = document.querySelector("#auth-connection-message");
const connectionNotice = document.querySelector("#connection-notice");
const connectionMessage = document.querySelector("#connection-message");
const transactionDialog = document.querySelector("#transaction-dialog");
const transactionForm = document.querySelector("#transaction-form");
const expenseFields = document.querySelector("#expense-fields");
const categorySelect = document.querySelector("#transaction-category");
const transactionMessage = document.querySelector("#transaction-message");
const dailyLimitForm = document.querySelector("#daily-limit-form");
const dailyLimitAmount = document.querySelector("#daily-limit-amount");
const dailyLimitMessage = document.querySelector("#daily-limit-message");
const profileForm = document.querySelector("#profile-form");
const profileMessage = document.querySelector("#profile-message");
const languageSelect = document.querySelector("#language-select");
const savingsGoalForm = document.querySelector("#savings-goal-form");
const savingsGoalMessage = document.querySelector("#savings-goal-message");

let authMode = "login";
let accessToken = sessionStorage.getItem(STORAGE_KEY);
let account = null;
let transactionType = "INCOME";
let categoriesLoaded = false;
let availableCategories = [];
let spendingChart = null;
let monthlyReportChart = null;
let categoryReportChart = null;
let dashboardTrendChart = null;
let latestDashboardData = null;
let latestReportData = null;
let latestGoalData = [];

const toastRegion = document.querySelector("#toast-region");
const themeToggle = document.querySelector("#theme-toggle");
const savedTheme = localStorage.getItem(THEME_STORAGE_KEY);
document.documentElement.dataset.theme = savedTheme === "light" ? "light" : "dark";

const today = new Date();
function renderTodayDate() {
  document.querySelector("#today-date").textContent = new Intl.DateTimeFormat(
    { en: "en-IN", ta: "ta-IN", hi: "hi-IN" }[i18n.getLanguage()], {
      weekday: "short",
      day: "numeric",
      month: "short",
      year: "numeric"
    }).format(today);
}
renderTodayDate();
const menuToggle = document.querySelector(".menu-toggle");
const sidebar = document.querySelector(".sidebar");
if (menuToggle && sidebar) {
  menuToggle.addEventListener("click", () => {
    const isOpen = sidebar.classList.toggle("open");
    menuToggle.setAttribute("aria-expanded", String(isOpen));
  });
}

function closeMobileNavigation() {
  if (!menuToggle || !sidebar) {
    return;
  }
  sidebar.classList.remove("open");
  menuToggle.setAttribute("aria-expanded", "false");
}

for (const link of document.querySelectorAll('a[href="#overview"], a[href="#settings"], a[href="#reports"], a[href="#savings"]')) {
  link.addEventListener("click", closeMobileNavigation);
}

function makeBasicToken(email, password) {
  const bytes = new TextEncoder().encode(`${email}:${password}`);
  const binary = Array.from(bytes, (byte) => String.fromCharCode(byte)).join("");
  return btoa(binary);
}

async function apiRequest(path, options = {}, token = accessToken) {
  const url = `${API_BASE}${path}`;
  const method = (options.method || "GET").toUpperCase();
  const headers = new Headers(options.headers || {});
  headers.set("Accept", "application/json");
  if (options.body) {
    headers.set("Content-Type", "application/json");
  }
  if (token) {
    headers.set("Authorization", `Basic ${token}`);
  }

  let response;
  try {
    response = await fetch(url, { ...options, headers });
  } catch (error) {
    console.error("SmartWallet API request failed:", { method, url, error });
    throw new Error("We couldn't reach your wallet just now. Check your connection and try again 🌤️");
  }
  const contentType = response.headers.get("content-type") || "";
  const body = contentType.includes("json") ? await response.json() : null;
  if (!response.ok) {
    console.error("SmartWallet API response failed:", {
      method,
      url,
      status: response.status,
      detail: body?.detail || body?.message || ""
    });
    if (response.status === 401 && token && token === accessToken) {
      signOut();
    }
    throw new Error(friendlyApiMessage(response.status, body?.detail || body?.message || ""));
  }
  return body;
}

function friendlyApiMessage(status, detail = "") {
  const message = String(detail).toLowerCase();
  if (message.includes("insufficient balance")) {
    return "Your wallet needs a little top-up first 💛 Add some income to continue.";
  }
  if (message.includes("date") && (message.includes("invalid") || message.includes("future"))) {
    return "Let's pick today or a past date 📅";
  }
  if (status === 401) {
    return "Let's check your email or password and try again 😊";
  }
  if (status === 409) {
    return "That email already has a SmartWallet account. Try signing in instead 😊";
  }
  if (status >= 500) {
    return detail || "Almost there! We're having trouble completing that right now. Please try once more 🌟";
  }
  if (status === 400 || status === 422) {
    return detail || "Almost there! Please check the details and try once more 🌟";
  }
  return "We couldn't complete that just now. Please try once more 🌟";
}

function showToast(type, message) {
  const tone = ["success", "info", "warning"].includes(type) ? type : "info";
  const toast = document.createElement("div");
  toast.className = `toast-notification toast-${tone}`;
  toast.setAttribute("role", "status");

  const icon = document.createElement("i");
  icon.className = `fa-solid ${tone === "success" ? "fa-circle-check" : tone === "warning" ? "fa-circle-info" : "fa-sparkles"}`;
  icon.setAttribute("aria-hidden", "true");
  const text = document.createElement("span");
  text.textContent = i18n.t(message);
  const close = document.createElement("button");
  close.type = "button";
  close.className = "toast-close";
  close.setAttribute("aria-label", "Dismiss notification");
  close.textContent = "×";
  close.addEventListener("click", () => toast.remove());

  toast.append(icon, text, close);
  toastRegion.append(toast);
  window.setTimeout(() => toast.remove(), 5500);
}

function categoryTheme(category) {
  return categoryThemes[String(category || "").trim().toLowerCase()] || defaultCategoryTheme;
}

window.addEventListener("error", (event) => {
  console.error("SmartWallet encountered an unexpected browser error:", event.error);
  showToast("warning", "Something unexpected happened. Please try again 🌟");
});
window.addEventListener("unhandledrejection", (event) => {
  console.error("SmartWallet encountered an unhandled request:", event.reason);
  showToast("warning", event.reason instanceof Error
    ? event.reason.message
    : "Almost there! Please try once more 🌟");
});
document.addEventListener("invalid", (event) => {
  event.preventDefault();
  const field = event.target;
  let message = "A couple of details need your attention. You can do it 😊";
  if (field.id === "transaction-date") {
    message = "Let's pick today or a past date 📅";
  } else if (field.id === "auth-name" && field.validity.valueMissing) {
    message = "Enter your name.";
  } else if (field.id === "auth-email") {
    message = field.validity.typeMismatch ? "Enter a valid email address." : "Enter your email address.";
  } else if (field.id === "auth-phone") {
    message = "Enter a 10-digit phone number.";
  } else if (field.id === "auth-password" && field.validity.tooShort) {
    message = "Use at least 8 characters.";
  } else if (field.id === "auth-password") {
    message = "Enter your password.";
  } else if (field.id === "profile-phone") {
    message = "Enter a 10-digit phone number.";
  }
  if (field.form === authForm) {
    authMessage.textContent = i18n.t(message);
  } else if (field.form === profileForm) {
    profileMessage.textContent = i18n.t(message);
  }
  showToast("info", message);
}, true);

function showAuth(message = "") {
  authScreen.hidden = false;
  appShell.hidden = true;
  authMessage.textContent = "";
  if (message) {
    showToast("info", message);
  }
  document.querySelector("#auth-email").focus();
}

function showApp() {
  authScreen.hidden = true;
  appShell.hidden = false;
  document.querySelector("#account-email").textContent = account.email;
  document.querySelector("#profile-name").value = account.name || "";
  document.querySelector("#profile-email").value = account.email;
  document.querySelector("#profile-phone").value = account.phone || "";
  languageSelect.value = i18n.getLanguage();
  updatePageView();
}

function signOut() {
  sessionStorage.removeItem(STORAGE_KEY);
  accessToken = null;
  account = null;
  window.location.hash = "";
  showAuth();
}

function setAuthMode(mode) {
  authMode = mode;
  const registering = mode === "register";
  document.querySelector("#auth-name-field").hidden = !registering;
  document.querySelector("#auth-phone-field").hidden = !registering;
  document.querySelector("#auth-name").required = registering;
  document.querySelector("#auth-phone").required = registering;
  document.querySelector("#auth-password-hint").hidden = !registering;
  authTitle.innerHTML = registering
    ? `${i18n.t("Create your account")}<span class="heading-dot">.</span>`
    : `${i18n.t("Welcome back")}<span class="heading-dot">.</span>`;
  authDescription.textContent = registering
    ? i18n.t("Your financial records will be private to your account.")
    : i18n.t("Sign in to see your personal finance dashboard.");
  authSubmit.textContent = i18n.t(registering ? "Create account" : "Sign in");
  authSwitchLabel.textContent = i18n.t(registering ? "Already have an account?" : "New to SmartWallet?");
  authSwitch.textContent = i18n.t(registering ? "Sign in" : "Create an account");
  authPassword.autocomplete = registering ? "new-password" : "current-password";
  authPassword.minLength = registering ? 8 : 1;
  authMessage.textContent = "";
}

function showConnectionError(message) {
  connectionNotice.classList.add("offline");
  connectionMessage.textContent = i18n.t("Your account data is taking a moment to load.");
  showToast("warning", message);
}

function setSummary(data) {
  for (const [key, value] of Object.entries(data)) {
    const target = document.querySelector(`[data-summary="${key}"]`);
    if (target) {
      countUpCurrency(target, Number(value));
    }
  }
}

function countUpCurrency(target, amount) {
  const finalValue = Number.isFinite(amount) ? amount : 0;
  if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
    target.textContent = currency.format(finalValue);
    return;
  }
  const startedAt = performance.now();
  const duration = 650;
  const animate = (time) => {
    const progress = Math.min((time - startedAt) / duration, 1);
    const eased = 1 - (1 - progress) ** 3;
    target.textContent = currency.format(finalValue * eased);
    if (progress < 1) {
      requestAnimationFrame(animate);
    }
  };
  requestAnimationFrame(animate);
}

function renderTransactions(transactions) {
  const list = document.querySelector("#transaction-list");
  const empty = document.querySelector("#transaction-empty");
  list.replaceChildren();
  empty.hidden = transactions.length > 0;

  for (const transaction of transactions) {
    const row = document.createElement("article");
    row.className = "transaction-row";

    const icon = document.createElement("span");
    const category = transaction.type === "INCOME" ? transaction.title : transaction.detail;
    const theme = categoryTheme(category);
    icon.className = `transaction-type category-badge ${transaction.type.toLowerCase()}`;
    icon.style.setProperty("--category-color", theme.color);
    icon.style.setProperty("--category-surface", theme.surface);
    icon.setAttribute("aria-label", i18n.t(category || transaction.type));
    const symbol = document.createElement("i");
    symbol.className = `fa-solid ${theme.icon}`;
    symbol.setAttribute("aria-hidden", "true");
    icon.append(symbol);

    const info = document.createElement("div");
    info.className = "transaction-info";
    const title = document.createElement("strong");
    title.textContent = transaction.title;
    const detail = document.createElement("span");
    const date = new Date(`${transaction.date}T00:00:00`);
    const formattedDate = new Intl.DateTimeFormat(
      { en: "en-IN", ta: "ta-IN", hi: "hi-IN" }[i18n.getLanguage()], {
      day: "numeric",
      month: "short",
      year: "numeric"
    }).format(date);
    detail.textContent = [i18n.t(transaction.detail), formattedDate].filter(Boolean).join(" · ");
    info.append(title, detail);

    const amount = document.createElement("strong");
    amount.className = `transaction-amount ${transaction.type.toLowerCase()}`;
    const prefix = transaction.type === "INCOME" ? "+" : "−";
    amount.textContent = `${prefix}${currency.format(Number(transaction.amount))}`;

    row.append(icon, info, amount);
    list.append(row);
  }
  i18n.apply();
}

function createCategoryDoughnutChart(canvas, categoryExpenses) {
  const chartText = getComputedStyle(document.documentElement)
    .getPropertyValue("--chart-text").trim() || "#a0aca3";
  const panelColor = getComputedStyle(document.documentElement)
    .getPropertyValue("--panel").trim() || "#171c19";
  return new Chart(canvas.getContext("2d"), {
    type: "doughnut",
    plugins: [doughnutCenterLabel],
    data: {
      labels: categoryExpenses.map((item) => i18n.t(item.category)),
      datasets: [{
        data: categoryExpenses.map((item) => Number(item.amount)),
        backgroundColor: categoryExpenses.map((item) => categoryTheme(item.category).color),
        borderColor: panelColor,
        borderWidth: 3,
        hoverOffset: 5
      }]
    },
    options: {
      maintainAspectRatio: false,
      cutout: "64%",
      plugins: {
        legend: {
          display: false
        },
        tooltip: {
          callbacks: {
            label: (item) => `${item.label}: ${currency.format(Number(item.raw))}`
          }
        }
      }
    }
  });
}

function renderCategoryLegend(categoryExpenses, target) {
  target.replaceChildren();
  target.hidden = categoryExpenses.length === 0;
  for (const item of categoryExpenses) {
    const row = document.createElement("li");
    const theme = categoryTheme(item.category);
    const badge = document.createElement("span");
    badge.className = "category-legend-icon";
    badge.style.setProperty("--category-color", theme.color);
    badge.style.setProperty("--category-surface", theme.surface);
    const icon = document.createElement("i");
    icon.className = `fa-solid ${theme.icon}`;
    icon.setAttribute("aria-hidden", "true");
    const label = document.createElement("span");
    label.textContent = i18n.t(item.category);
    const amount = document.createElement("strong");
    amount.textContent = currency.format(Number(item.amount));
    badge.append(icon);
    row.append(badge, label, amount);
    target.append(row);
  }
}

function renderCategoryChart(categoryExpenses) {
  const chartContainer = document.querySelector("#chart-container");
  const chartEmpty = document.querySelector("#chart-empty");
  const chartEmptyTitle = document.querySelector("#chart-empty-title");
  const chartEmptyDescription = document.querySelector("#chart-empty-description");

  if (typeof Chart === "undefined") {
    chartContainer.hidden = true;
    chartEmpty.hidden = false;
    chartEmptyTitle.textContent = "Chart unavailable";
    chartEmptyDescription.textContent = "Check your internet connection and reload to load Chart.js.";
    showToast("info", "Charts are taking a moment to load. Please refresh if they don't appear.");
    return;
  }

  if (spendingChart) {
    spendingChart.destroy();
    spendingChart = null;
  }
  if (categoryExpenses.length === 0) {
    chartContainer.hidden = true;
    document.querySelector("#spending-legend").hidden = true;
    chartEmpty.hidden = false;
    chartEmptyTitle.textContent = "No expenses this month yet";
    chartEmptyDescription.textContent = "Add expenses to see your spending by category.";
    return;
  }

  spendingChart = createCategoryDoughnutChart(
    document.querySelector("#spending-chart"),
    categoryExpenses);
  renderCategoryLegend(categoryExpenses, document.querySelector("#spending-legend"));
  chartContainer.hidden = false;
  chartEmpty.hidden = true;
}

function renderDailyLimit(dailyLimit, todayExpenses) {
  const ring = document.querySelector("#limit-progress-ring");
  const progressValue = document.querySelector("#limit-progress-value");
  const title = document.querySelector("#limit-summary-title");
  const description = document.querySelector("#limit-summary-description");
  const limit = dailyLimit.amount === null ? null : Number(dailyLimit.amount);
  const spent = Number(todayExpenses);

  dailyLimitAmount.value = limit === null ? "" : limit.toFixed(2);
  if (limit === null) {
    ring.style.setProperty("--limit-progress", "0%");
    ring.style.setProperty("--limit-color", "#42d392");
    ring.setAttribute("aria-valuenow", "0");
    progressValue.textContent = "—";
    title.textContent = i18n.t("No limit set");
    description.textContent = `${currency.format(spent)} ${i18n.t("spent today")}. ${i18n.t("Set a daily limit below to track progress.")}`;
    i18n.apply();
    return;
  }

  const ratio = spent / limit;
  const progress = Math.min(Math.round(ratio * 100), 100);
  const remaining = limit - spent;
  ring.style.setProperty("--limit-progress", `${progress}%`);
  ring.style.setProperty("--limit-color", ratio >= 1 ? "#e3a34f" : ratio >= 0.75 ? "#e6ce70" : "#42d392");
  ring.setAttribute("aria-valuenow", String(progress));
  progressValue.textContent = `${progress}%`;
  title.textContent = `${currency.format(spent)} ${i18n.t("spent today")}`;
  description.textContent = remaining >= 0
    ? `${currency.format(remaining)} ${i18n.t("remaining of")} ${currency.format(limit)}`
    : `${currency.format(Math.abs(remaining))} ${i18n.t("over your")} ${currency.format(limit)} ${i18n.t("limit")}`;
  i18n.apply();
}

function renderDashboardTrend(monthlyTotals) {
  const container = document.querySelector("#dashboard-trend-container");
  const empty = document.querySelector("#dashboard-trend-empty");
  if (dashboardTrendChart) {
    dashboardTrendChart.destroy();
    dashboardTrendChart = null;
  }
  const hasActivity = monthlyTotals.some(
    (month) => Number(month.income) > 0 || Number(month.expenses) > 0);
  container.hidden = !hasActivity;
  empty.hidden = hasActivity;
  if (!hasActivity || typeof Chart === "undefined") {
    return;
  }

  const chartText = getComputedStyle(document.documentElement)
    .getPropertyValue("--chart-text").trim() || "#a0aca3";
  const chartGrid = getComputedStyle(document.documentElement)
    .getPropertyValue("--chart-grid").trim() || "#28302b";
  const locale = { en: "en-IN", ta: "ta-IN", hi: "hi-IN" }[i18n.getLanguage()];
  const labels = monthlyTotals.map((month) => new Intl.DateTimeFormat(locale, {
    month: "short"
  }).format(new Date(`${month.month}-01T00:00:00`)));
  dashboardTrendChart = new Chart(document.querySelector("#dashboard-trend-chart").getContext("2d"), {
    type: "line",
    data: {
      labels,
      datasets: [
        {
          label: i18n.t("Income"),
          data: monthlyTotals.map((month) => Number(month.income)),
          borderColor: "#38a878",
          backgroundColor: "rgba(56, 168, 120, .12)",
          fill: true,
          tension: .38,
          pointRadius: 3,
          pointHoverRadius: 5
        },
        {
          label: i18n.t("Expenses"),
          data: monthlyTotals.map((month) => Number(month.expenses)),
          borderColor: "#e3a34f",
          backgroundColor: "rgba(227, 163, 79, .08)",
          fill: true,
          tension: .38,
          pointRadius: 3,
          pointHoverRadius: 5
        }
      ]
    },
    options: {
      maintainAspectRatio: false,
      animation: { duration: 700, easing: "easeOutQuart" },
      interaction: { intersect: false, mode: "index" },
      scales: {
        x: { grid: { display: false }, ticks: { color: chartText, font: { size: 10 } } },
        y: {
          beginAtZero: true,
          grid: { color: chartGrid },
          ticks: { color: chartText, callback: (value) => currency.format(Number(value)) }
        }
      },
      plugins: {
        legend: {
          position: "bottom",
          labels: { color: chartText, padding: 14, usePointStyle: true, pointStyle: "circle" }
        },
        tooltip: {
          callbacks: {
            label: (item) => `${item.dataset.label}: ${currency.format(Number(item.raw))}`
          }
        }
      }
    }
  });
}

function renderDashboardGoal(goals) {
  const content = document.querySelector("#dashboard-goal-content");
  const empty = document.querySelector("#dashboard-goal-empty");
  const goal = goals[0];
  if (!goal) {
    content.hidden = true;
    empty.hidden = false;
    i18n.apply();
    return;
  }

  const targetAmount = Number(goal.targetAmount);
  const savedAmount = Number(goal.savedAmount);
  const progress = targetAmount > 0 ? Math.min(Math.round(savedAmount / targetAmount * 100), 100) : 0;
  const ring = document.querySelector("#dashboard-goal-ring");
  ring.style.setProperty("--goal-progress", `${progress}%`);
  ring.setAttribute("aria-valuenow", String(progress));
  document.querySelector("#dashboard-goal-percent").textContent = `${progress}%`;
  document.querySelector("#dashboard-goal-name").textContent = goal.name;
  document.querySelector("#dashboard-goal-amounts").textContent =
    `${currency.format(savedAmount)} of ${currency.format(targetAmount)}`;
  content.hidden = false;
  empty.hidden = true;
  i18n.apply();
}

async function loadDashboard() {
  const data = await apiRequest("/api/dashboard");
  latestDashboardData = data;
  setSummary(data);
  renderCategoryChart(data.categoryExpenses);
  renderDailyLimit(data.dailyLimit, data.todayExpenses);
  renderTransactions(data.transactions);
  connectionNotice.classList.remove("offline");
  connectionMessage.textContent = `${i18n.t("Backend connected. Signed in as")} ${account.email}.`;

  const [reportsResult, goalsResult] = await Promise.allSettled([
    apiRequest("/api/reports"),
    apiRequest("/api/savings-goals")
  ]);
  if (reportsResult.status === "fulfilled") {
    latestReportData = reportsResult.value;
    renderDashboardTrend(reportsResult.value.monthlyTotals);
  } else {
    showToast("info", "Your monthly trend will be ready when reports are available.");
  }
  if (goalsResult.status === "fulfilled") {
    latestGoalData = goalsResult.value;
    renderDashboardGoal(goalsResult.value);
  } else {
    showToast("info", "Your savings goal progress will be ready shortly.");
  }
  i18n.apply();
}

function renderReports(data) {
  latestReportData = data;
  const monthlyContainer = document.querySelector("#monthly-report-container");
  const monthlyEmpty = document.querySelector("#monthly-report-empty");
  const categoryContainer = document.querySelector("#category-report-container");
  const categoryEmpty = document.querySelector("#category-report-empty");
  const summary = data.summary;
  document.querySelector("#report-total-income").textContent = currency.format(Number(summary.income));
  document.querySelector("#report-total-expenses").textContent = currency.format(Number(summary.expenses));
  document.querySelector("#report-total-savings").textContent =
    currency.format(Number(summary.savingsContribution));
  document.querySelector("#report-total-balance").textContent =
    currency.format(Number(summary.closingBalance));
  const locale = { en: "en-IN", ta: "ta-IN", hi: "hi-IN" }[i18n.getLanguage()];
  document.querySelector("#report-category-period").textContent =
    new Intl.DateTimeFormat(locale, { month: "long", year: "numeric" })
      .format(new Date(`${summary.month}-01T00:00:00`));

  if (typeof Chart === "undefined") {
    showToast("info", "Charts are taking a moment to load. Please refresh if they don't appear.");
    return;
  }
  if (monthlyReportChart) {
    monthlyReportChart.destroy();
    monthlyReportChart = null;
  }
  if (categoryReportChart) {
    categoryReportChart.destroy();
    categoryReportChart = null;
  }

  const hasMonthlyActivity = data.monthlyTotals.some(
    (month) => Number(month.income) > 0 || Number(month.expenses) > 0);
  monthlyContainer.hidden = !hasMonthlyActivity;
  monthlyEmpty.hidden = hasMonthlyActivity;
  if (hasMonthlyActivity) {
    const chartText = getComputedStyle(document.documentElement)
      .getPropertyValue("--chart-text").trim() || "#a0aca3";
    const chartGrid = getComputedStyle(document.documentElement)
      .getPropertyValue("--chart-grid").trim() || "#28302b";
    const labels = data.monthlyTotals.map((month) => new Intl.DateTimeFormat(locale, {
      month: "short",
      year: "numeric"
    }).format(new Date(`${month.month}-01T00:00:00`)));
    monthlyReportChart = new Chart(document.querySelector("#monthly-report-chart").getContext("2d"), {
      type: "bar",
      data: {
        labels,
        datasets: [
          {
            label: i18n.t("Income"),
            data: data.monthlyTotals.map((month) => Number(month.income)),
            backgroundColor: "#55d99a",
            borderRadius: 4
          },
          {
            label: i18n.t("Expenses"),
            data: data.monthlyTotals.map((month) => Number(month.expenses)),
            backgroundColor: "#e7a66e",
            borderRadius: 4
          }
        ]
      },
      options: {
        maintainAspectRatio: false,
        scales: {
          x: {
            grid: { display: false },
            ticks: { color: chartText, font: { size: 10 } }
          },
          y: {
            beginAtZero: true,
            grid: { color: chartGrid },
            ticks: {
              color: chartText,
              callback: (value) => currency.format(Number(value))
            }
          }
        },
        plugins: {
          legend: {
            position: "bottom",
            labels: { color: chartText, padding: 14, boxWidth: 9, font: { size: 10 } }
          },
          tooltip: {
            callbacks: {
              label: (item) => `${item.dataset.label}: ${currency.format(Number(item.raw))}`
            }
          }
        }
      }
    });
  }

  categoryContainer.hidden = data.categoryExpenses.length === 0;
  categoryEmpty.hidden = data.categoryExpenses.length > 0;
  renderCategoryLegend(data.categoryExpenses, document.querySelector("#category-report-legend"));
  if (data.categoryExpenses.length > 0) {
    categoryReportChart = createCategoryDoughnutChart(
      document.querySelector("#category-report-chart"),
      data.categoryExpenses);
  }
}

async function loadReports() {
  const message = document.querySelector("#reports-message");
  message.hidden = true;
  message.textContent = "";
  try {
    const selectedMonth = document.querySelector("#report-month").value;
    const data = await apiRequest(`/api/reports?month=${encodeURIComponent(selectedMonth)}`);
    renderReports(data);
  } catch (error) {
    showToast("warning", error.message);
    console.error("SmartWallet reports load failed:", error);
  }
}

function renderSavingsGoals(goals) {
  const locale = { en: "en-IN", ta: "ta-IN", hi: "hi-IN" }[i18n.getLanguage()];
  const list = document.querySelector("#savings-goals-list");
  const empty = document.querySelector("#savings-goals-empty");
  list.replaceChildren();
  empty.hidden = goals.length > 0;

  for (const goal of goals) {
    const targetAmount = Number(goal.targetAmount);
    const savedAmount = Number(goal.savedAmount);
    const progress = Math.min(Math.round(savedAmount / targetAmount * 100), 100);

    const card = document.createElement("article");
    card.className = "savings-goal-card";

    const heading = document.createElement("div");
    heading.className = "savings-goal-heading";
    const name = document.createElement("strong");
    name.textContent = goal.name;
    const targetDate = document.createElement("span");
    targetDate.className = "savings-goal-date";
    targetDate.textContent = goal.targetDate
      ? new Intl.DateTimeFormat(locale, { day: "numeric", month: "short", year: "numeric" })
        .format(new Date(`${goal.targetDate}T00:00:00`))
      : i18n.t("No target date");
    heading.append(name, targetDate);

    const amounts = document.createElement("div");
    amounts.className = "savings-goal-amounts";
    const saved = document.createElement("strong");
    saved.textContent = currency.format(savedAmount);
    const target = document.createElement("span");
    target.textContent = `${i18n.t("of")} ${currency.format(targetAmount)}`;
    const percentage = document.createElement("span");
    percentage.className = "savings-goal-percent";
    percentage.textContent = `${progress}%`;
    amounts.append(saved, target, percentage);

    const progressBar = document.createElement("div");
    progressBar.className = "goal-progress-track";
    progressBar.setAttribute("role", "progressbar");
    progressBar.setAttribute("aria-label", `${goal.name} savings progress`);
    progressBar.setAttribute("aria-valuemin", "0");
    progressBar.setAttribute("aria-valuemax", "100");
    progressBar.setAttribute("aria-valuenow", String(progress));
    const progressFill = document.createElement("div");
    progressFill.className = `goal-progress-fill${progress === 100 ? " complete" : ""}`;
    progressFill.style.width = `${progress}%`;
    progressBar.append(progressFill);

    card.append(heading, amounts, progressBar);
    list.append(card);
  }
  i18n.apply();
}

async function loadSavingsGoals() {
  const message = document.querySelector("#savings-load-message");
  message.hidden = true;
  message.textContent = "";
  try {
    const goals = await apiRequest("/api/savings-goals");
    latestGoalData = goals;
    renderSavingsGoals(goals);
    renderDashboardGoal(goals);
  } catch (error) {
    showToast("warning", error.message);
    console.error("SmartWallet savings goals load failed:", error);
  }
}

async function downloadPdf(path, filename) {
  const requestUrl = `${API_BASE}${path}`;
  try {
    const response = await fetch(requestUrl, {
      headers: {
        Accept: "application/pdf",
        Authorization: `Basic ${accessToken}`
      }
    });
    if (!response.ok) {
      const contentType = response.headers.get("content-type") || "";
      const body = contentType.includes("application/json") ? await response.json() : null;
      console.error("SmartWallet PDF request failed:", {
        method: "GET",
        url: requestUrl,
        status: response.status,
        detail: body?.detail || body?.message || ""
      });
      throw new Error(friendlyApiMessage(response.status, body?.detail || body?.message || ""));
    }
    const downloadUrl = window.URL.createObjectURL(await response.blob());
    const link = document.createElement("a");
    link.href = downloadUrl;
    link.download = filename;
    link.click();
    link.remove();
    setTimeout(() => window.URL.revokeObjectURL(downloadUrl), 1000);
    showToast("success", "Your statement has been downloaded 📄");
    return true;
  } catch (error) {
    if (error instanceof TypeError) {
      console.error("SmartWallet PDF request failed:", { method: "GET", url: requestUrl, error });
    }
    showToast("warning", error instanceof TypeError
      ? "We couldn't reach your wallet just now. Check your connection and try again 🌤️"
      : error.message);
    return false;
  }
}

async function generateStatement(selectedMonth) {
  const [year, month] = selectedMonth.split("-");
  await downloadPdf(
    `/api/reports/statement?month=${Number(month)}&year=${year}`,
    `SmartWallet_Statement_${selectedMonth}.pdf`);
}

async function downloadReportStatement() {
  const selectedMonth = document.querySelector("#report-month").value;
  if (!/^\d{4}-\d{2}$/.test(selectedMonth)) {
    showToast("info", "Choose a month first to prepare the statement 📅");
    return;
  }
  await generateStatement(selectedMonth);
}

async function loadCategories() {
  if (categoriesLoaded) {
    return;
  }
  const categories = await apiRequest("/api/categories");
  availableCategories = categories;
  categorySelect.replaceChildren();
  const placeholder = document.createElement("option");
  placeholder.value = "";
  placeholder.textContent = i18n.t("Select a category");
  categorySelect.append(placeholder);
  for (const category of categories) {
    const option = document.createElement("option");
    option.value = category.id;
    option.textContent = i18n.t(category.name);
    categorySelect.append(option);
  }
  renderCategoryPicker(categories);
  categoriesLoaded = true;
  i18n.apply();
}

function renderCategoryPicker(categories) {
  const picker = document.querySelector("#category-picker");
  picker.replaceChildren();
  for (const category of categories) {
    const theme = categoryTheme(category.name);
    const button = document.createElement("button");
    button.className = "category-choice";
    button.type = "button";
    button.setAttribute("role", "radio");
    button.setAttribute("aria-checked", "false");
    button.dataset.categoryId = String(category.id);
    button.tabIndex = picker.childElementCount === 0 ? 0 : -1;
    button.style.setProperty("--category-color", theme.color);
    button.style.setProperty("--category-surface", theme.surface);
    button.setAttribute("aria-label", i18n.t(category.name));
    const icon = document.createElement("i");
    icon.className = `fa-solid ${theme.icon}`;
    icon.setAttribute("aria-hidden", "true");
    const label = document.createElement("span");
    label.textContent = i18n.t(category.name);
    button.append(icon, label);
    button.addEventListener("click", () => selectCategory(category.id));
    button.addEventListener("keydown", (event) => {
      if (!["ArrowRight", "ArrowDown", "ArrowLeft", "ArrowUp"].includes(event.key)) {
        return;
      }
      event.preventDefault();
      const choices = [...picker.querySelectorAll(".category-choice")];
      const currentIndex = choices.indexOf(button);
      const direction = event.key === "ArrowRight" || event.key === "ArrowDown" ? 1 : -1;
      const next = choices[(currentIndex + direction + choices.length) % choices.length];
      selectCategory(next.dataset.categoryId);
      next.focus();
    });
    picker.append(button);
  }
}

function selectCategory(categoryId) {
  categorySelect.value = String(categoryId);
  for (const button of document.querySelectorAll(".category-choice")) {
    const selected = button.dataset.categoryId === String(categoryId);
    button.setAttribute("aria-checked", String(selected));
    button.tabIndex = selected ? 0 : -1;
  }
}

function openTransactionDialog(type) {
  transactionType = type;
  transactionForm.reset();
  categorySelect.value = "";
  const categoryChoices = document.querySelectorAll(".category-choice");
  categoryChoices.forEach((button, index) => {
    button.setAttribute("aria-checked", "false");
    button.tabIndex = index === 0 ? 0 : -1;
  });
  transactionMessage.textContent = "";
  const localToday = new Date();
  localToday.setMinutes(localToday.getMinutes() - localToday.getTimezoneOffset());
  document.querySelector("#transaction-date").value = localToday.toISOString().slice(0, 10);
  const isExpense = type === "EXPENSE";
  document.querySelector("#transaction-title").textContent = i18n.t(isExpense ? "Add expense" : "Add income");
  document.querySelector("#transaction-name-label").textContent = i18n.t(isExpense ? "Title" : "Source");
  document.querySelector("#transaction-name").maxLength = isExpense ? 160 : 120;
  document.querySelector("#transaction-notes").maxLength = isExpense ? 2000 : 1000;
  expenseFields.hidden = !isExpense;
  for (const field of expenseFields.querySelectorAll("select")) {
    field.disabled = !isExpense;
  }
  transactionDialog.showModal();
  if (isExpense) {
    loadCategories().catch((error) => showToast("warning", error.message));
  }
  document.querySelector("#transaction-name").focus();
}

function setTheme(theme) {
  const selectedTheme = theme === "light" ? "light" : "dark";
  document.documentElement.dataset.theme = selectedTheme;
  localStorage.setItem(THEME_STORAGE_KEY, selectedTheme);
  const lightMode = selectedTheme === "light";
  themeToggle.setAttribute("aria-label", i18n.t(`Switch to ${lightMode ? "dark" : "light"} mode`));
  themeToggle.querySelector("i").className = `fa-solid ${lightMode ? "fa-moon" : "fa-sun"}`;
  themeToggle.querySelector("span").textContent = i18n.t(`${lightMode ? "Dark" : "Light"} mode`);
  if (latestDashboardData) {
    renderCategoryChart(latestDashboardData.categoryExpenses);
  }
  if (latestReportData) {
    renderDashboardTrend(latestReportData.monthlyTotals);
    renderReports(latestReportData);
  }
  i18n.apply();
}

async function initialize() {
  const healthUrl = `${API_BASE}/api/health`;
  try {
    const response = await fetch(healthUrl, {
      headers: { Accept: "application/json" }
    });
    if (!response.ok) {
      console.error("SmartWallet API health check failed:", {
        method: "GET",
        url: healthUrl,
        status: response.status
      });
      throw new Error(`Backend returned HTTP ${response.status}`);
    }
    const health = await response.json();
    if (health.status !== "UP") {
      throw new Error("Backend health check did not report UP");
    }
    authConnectionNotice.classList.remove("offline");
    authConnectionMessage.textContent = i18n.t("Backend connected. Sign in or create your account.");
  } catch (error) {
    authConnectionNotice.classList.add("offline");
    authConnectionMessage.textContent = i18n.t("Backend unavailable. Start the SmartWallet API and connect MySQL.");
    authSubmit.disabled = true;
    console.error("SmartWallet API health check failed:", { method: "GET", url: healthUrl, error });
    showToast("warning", "Your wallet is offline for a moment. Start the SmartWallet API and try again 🌤️");
    showAuth();
    return;
  }

  if (accessToken) {
    try {
      account = await apiRequest("/api/auth/me");
    } catch (error) {
      sessionStorage.removeItem(STORAGE_KEY);
      accessToken = null;
      account = null;
      showAuth(error.message);
      return;
    }
    showApp();
    try {
      await loadDashboard();
    } catch (error) {
      showConnectionError("Your account overview is taking a moment to load. Please try again 🌟");
      console.error("SmartWallet dashboard load failed:", error);
    }
    return;
  }
  showAuth();
}

function updatePageView() {
  const currentPage = window.location.hash.slice(1);
  const settingsVisible = currentPage === "settings";
  const reportsVisible = currentPage === "reports";
  const savingsVisible = currentPage === "savings";
  document.querySelector("#overview-page").hidden = settingsVisible || reportsVisible || savingsVisible;
  document.querySelector("#settings-page").hidden = !settingsVisible;
  document.querySelector("#reports-page").hidden = !reportsVisible;
  document.querySelector("#savings-page").hidden = !savingsVisible;
  document.querySelector("#overview-link").classList.toggle("active", !settingsVisible && !reportsVisible && !savingsVisible);
  document.querySelector("#settings-link").classList.toggle("active", settingsVisible);
  document.querySelector("#reports-link").classList.toggle("active", reportsVisible);
  document.querySelector("#savings-link").classList.toggle("active", savingsVisible);
  document.querySelector("#overview-link").setAttribute("aria-current", !settingsVisible && !reportsVisible && !savingsVisible ? "page" : "false");
  document.querySelector("#settings-link").setAttribute("aria-current", settingsVisible ? "page" : "false");
  document.querySelector("#reports-link").setAttribute("aria-current", reportsVisible ? "page" : "false");
  document.querySelector("#savings-link").setAttribute("aria-current", savingsVisible ? "page" : "false");
  const pageTitle = settingsVisible
    ? "Settings"
    : reportsVisible ? "Reports" : savingsVisible ? "Savings goals" : "Overview";
  document.querySelector("#breadcrumb-current").textContent = i18n.t(pageTitle);
  if (reportsVisible && account) {
    loadReports();
  }
  if (savingsVisible && account) {
    loadSavingsGoals();
  }
}

window.addEventListener("hashchange", updatePageView);
const currentMonthValue = [
  new Date().getFullYear(),
  String(new Date().getMonth() + 1).padStart(2, "0")
].join("-");
document.querySelector("#report-month").value = currentMonthValue;
updatePageView();
document.querySelector("#report-month").addEventListener("change", () => {
  if (account) {
    loadReports();
  }
});
themeToggle.addEventListener("click", () => {
  setTheme(document.documentElement.dataset.theme === "dark" ? "light" : "dark");
});
setTheme(document.documentElement.dataset.theme);
languageSelect.value = i18n.getLanguage();
languageSelect.addEventListener("change", () => i18n.setLanguage(languageSelect.value));
window.addEventListener("smartwallet:languagechange", () => {
  i18n.apply();
  renderTodayDate();
  updatePageView();
  if (!authScreen.hidden) setAuthMode(authMode);
  setTheme(document.documentElement.dataset.theme);
  if (latestDashboardData) {
    renderDailyLimit(latestDashboardData.dailyLimit, latestDashboardData.todayExpenses);
  }
  if (categoriesLoaded) {
    const selectedCategory = categorySelect.value;
    categorySelect.options[0].textContent = i18n.t("Select a category");
    for (let index = 1; index < categorySelect.options.length; index += 1) {
      categorySelect.options[index].textContent = i18n.t(availableCategories[index - 1].name);
    }
    renderCategoryPicker(availableCategories);
    if (selectedCategory) selectCategory(selectedCategory);
  }
  document.querySelector("#transaction-title").textContent =
    i18n.t(transactionType === "EXPENSE" ? "Add expense" : "Add income");
  document.querySelector("#transaction-name-label").textContent =
    i18n.t(transactionType === "EXPENSE" ? "Title" : "Source");
  if (latestDashboardData) {
    renderTransactions(latestDashboardData.transactions);
  }
  if (latestReportData) {
    renderDashboardTrend(latestReportData.monthlyTotals);
    renderReports(latestReportData);
  }
  if (latestGoalData.length) renderSavingsGoals(latestGoalData);
});

authSwitch.addEventListener("click", () => {
  setAuthMode(authMode === "login" ? "register" : "login");
});
authForm.addEventListener("input", (event) => {
  if (event.target.form === authForm && authMessage.textContent) {
    authMessage.textContent = "";
  }
});

authForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  authSubmit.disabled = true;
  authMessage.textContent = "";

  const email = document.querySelector("#auth-email").value.trim().toLowerCase();
  const password = authPassword.value;
  const name = document.querySelector("#auth-name").value.trim();
  const phone = document.querySelector("#auth-phone").value.trim();
  const candidateToken = makeBasicToken(email, password);
  try {
    if (authMode === "register") {
      await apiRequest("/api/auth/register", {
        method: "POST",
        body: JSON.stringify({ name, email, phone, password })
      }, null);
    }
    const authenticatedAccount = await apiRequest("/api/auth/me", {}, candidateToken);
    accessToken = candidateToken;
    sessionStorage.setItem(STORAGE_KEY, accessToken);
    account = authenticatedAccount;
    authForm.reset();
    showApp();
  } catch (error) {
    showToast("warning", error.message);
  } finally {
    authSubmit.disabled = false;
  }
  if (account) {
    try {
      await loadDashboard();
    } catch (error) {
      showConnectionError("Your dashboard is taking a moment to load. Please try again 🌟");
      console.error("SmartWallet dashboard load failed:", error);
    }
  }
});

document.querySelector("#sign-out").addEventListener("click", signOut);
document.querySelector("#settings-sign-out").addEventListener("click", signOut);
document.querySelector("#add-income").addEventListener("click", () => openTransactionDialog("INCOME"));
document.querySelector("#add-expense").addEventListener("click", () => openTransactionDialog("EXPENSE"));
document.querySelector("#close-transaction").addEventListener("click", () => transactionDialog.close());
document.querySelector("#download-report-statement").addEventListener("click", downloadReportStatement);

profileForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const saveButton = document.querySelector("#save-profile");
  saveButton.disabled = true;
  profileMessage.textContent = "";
  try {
    account = await apiRequest("/api/auth/profile", {
      method: "PUT",
      body: JSON.stringify({
        name: document.querySelector("#profile-name").value.trim(),
        phone: document.querySelector("#profile-phone").value.trim()
      })
    });
    document.querySelector("#account-email").textContent = account.email;
    showToast("success", "Profile updated successfully.");
  } catch (error) {
    profileMessage.textContent = error.message;
    showToast("warning", error.message);
  } finally {
    saveButton.disabled = false;
  }
});

dailyLimitForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const saveButton = document.querySelector("#save-daily-limit");
  saveButton.disabled = true;
  try {
    await apiRequest("/api/daily-limit", {
      method: "PUT",
      body: JSON.stringify({ amount: Number(dailyLimitAmount.value) })
    });
    await loadDashboard();
    showToast("success", "Daily spending limit saved. You're building a steady habit 🌱");
  } catch (error) {
    showToast("warning", error.message);
  } finally {
    saveButton.disabled = false;
  }
});

savingsGoalForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const saveButton = document.querySelector("#save-savings-goal");
  const form = new FormData(savingsGoalForm);
  const targetDate = form.get("targetDate");
  saveButton.disabled = true;
  try {
    await apiRequest("/api/savings-goals", {
      method: "POST",
      body: JSON.stringify({
        name: form.get("name"),
        targetAmount: Number(form.get("targetAmount")),
        savedAmount: Number(form.get("savedAmount")),
        targetDate: targetDate || null
      })
    });
    savingsGoalForm.reset();
    await loadSavingsGoals();
    showToast("success", "Savings goal added. One step closer to what matters ✨");
  } catch (error) {
    showToast("warning", error.message);
  } finally {
    saveButton.disabled = false;
  }
});

transactionForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const saveButton = document.querySelector("#save-transaction");
  const form = new FormData(transactionForm);
  const isExpense = transactionType === "EXPENSE";
  const entryDate = String(form.get("date") || "");
  const currentDate = new Date();
  currentDate.setMinutes(currentDate.getMinutes() - currentDate.getTimezoneOffset());
  const todayValue = currentDate.toISOString().slice(0, 10);
  if (!entryDate || entryDate > todayValue) {
    showToast("info", "Let's pick today or a past date 📅");
    return;
  }
  if (isExpense && !categorySelect.value) {
    showToast("info", "Choose a category to keep this expense organized 😊");
    return;
  }
  saveButton.disabled = true;
  const payload = {
    amount: Number(form.get("amount")),
    date: form.get("date"),
    ...(isExpense
      ? {
          categoryId: Number(form.get("categoryId")),
          title: form.get("name"),
          paymentMethod: form.get("paymentMethod"),
          notes: form.get("notes")
        }
      : {
          source: form.get("name"),
          description: form.get("notes")
        })
  };
  try {
    await apiRequest(isExpense ? "/api/expenses" : "/api/incomes", {
      method: "POST",
      body: JSON.stringify(payload)
    });
    transactionDialog.close();
    await loadDashboard();
    showToast("success", isExpense
      ? "Expense saved. Every little detail helps you stay in control 🌿"
      : "Income saved. Nice work growing your wallet ✨");
  } catch (error) {
    showToast("warning", error.message);
  } finally {
    saveButton.disabled = false;
  }
});

initialize();
