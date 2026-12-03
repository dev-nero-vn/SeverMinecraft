const pairFromFragment = new URLSearchParams(location.hash.replace(/^#/, "")).get("pair");
if (pairFromFragment) {
  sessionStorage.setItem("tideusPairToken", pairFromFragment);
  history.replaceState(null, "", location.pathname + location.search);
}
const $ = (id) => document.getElementById(id);
const elements = {
  hostState: $("hostState"), hostWarning: $("hostWarning"), grid: $("instanceGrid"),
  empty: $("emptyState"), createDialog: $("createDialog"), setupDialog: $("setupDialog"),
  toast: $("toast"), createForm: $("createForm")
};
let hostData = null;
let instances = [];
let toastTimer = null;

async function api(path, options = {}) {
  const response = await fetch(path, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...(sessionStorage.getItem("tideusPairToken")
        ? { "X-Tideus-Token": sessionStorage.getItem("tideusPairToken") }
        : {}),
      ...(options.headers || {})
    }
  });
  const text = await response.text();
  let data = {};
  try { data = text ? JSON.parse(text) : {}; } catch { data = { detail: text }; }
  if (!response.ok) throw new Error(data.detail || data.message || ("HTTP " + response.status));
  return data;
}

function showToast(message, isError = false) {
  elements.toast.textContent = message;
  elements.toast.classList.toggle("error", isError);
  elements.toast.classList.add("show");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => elements.toast.classList.remove("show"), 3600);
}

function formatBytes(value) {
  if (!value) return "—";
  const gb = value / (1024 ** 3);
  return gb >= 1 ? gb.toFixed(1) + " GB" : (value / (1024 ** 2)).toFixed(0) + " MB";
}

function statusLabel(status) {
  return ({
    preparing: "Đang tạo",
    starting: "Đang bật",
    running: "Đang chạy",
    stopping: "Đang tắt",
    stopped: "Đã tắt",
    error: "Có lỗi"
  })[status] || status;
}

function renderHost() {
  if (!hostData) return;
  const ready = Boolean(hostData.ready);
  elements.hostState.classList.toggle("online", ready);
  elements.hostState.innerHTML = "<i></i>" + (ready ? " Linux host sẵn sàng" : " Host cần thiết lập");
  $("cpuCount").textContent = String(hostData.cpu_count || "—") + " lõi";
  $("memoryAvailable").textContent = formatBytes(hostData.memory_available);
  const rows = [
    ["Docker Engine", hostData.docker_ok, hostData.docker_message],
    ["Binder riêng cho nhiều Android", hostData.binder_slots >= 1, hostData.binder_slots + " / " + hostData.max_instances + " khe khả dụng"],
    ["Android Debug Bridge", hostData.adb_ok, hostData.adb_ok ? "Đã sẵn sàng" : "Chưa cài adb"],
    ["scrcpy màn hình", hostData.scrcpy_ok, hostData.scrcpy_ok ? "Đã sẵn sàng" : "Chưa cài scrcpy"],
    ["Màn hình Linux", hostData.display_ok, hostData.display_ok ? "Có phiên đồ họa" : "Cần chạy trong Wayland/X11"]
  ];
  $("hostChecks").innerHTML = rows.map(([name, ok, detail]) =>
    '<div class="check-row"><span>' + escapeHtml(name) + '<small style="display:block;color:#71869e;margin-top:4px">' +
    escapeHtml(detail || "") + '</small></span><span class="' + (ok ? "ok" : "bad") + '">' +
    (ok ? "SẴN SÀNG" : "THIẾU") + "</span></div>"
  ).join("");
  const problems = rows.filter(row => !row[1]);
  elements.hostWarning.classList.toggle("hidden", problems.length === 0);
  if (problems.length) {
    elements.hostWarning.innerHTML = "<strong>Linux host chưa sẵn sàng đầy đủ.</strong><br>" +
      problems.map(row => "• " + escapeHtml(row[0]) + ": " + escapeHtml(row[2])).join("<br>") +
      '<br>Mở mục “Kiểm tra Linux host” để xem bước thiết lập một lần.';
  }
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, ch => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[ch]);
}

function renderInstances() {
  const running = instances.filter(item => item.status === "running").length;
  $("totalCount").textContent = String(instances.length);
  $("runningCount").textContent = String(running);
  $("heroCount").textContent = String(instances.length);
  elements.empty.classList.toggle("hidden", instances.length > 0);
  elements.grid.innerHTML = instances.map(item => {
    const preparing = item.status === "preparing" || item.status === "starting";
    const canOpen = !preparing && item.status !== "error";
    const canDelete = item.status !== "preparing";
    return '<article class="machine-card" data-id="' + escapeHtml(item.id) + '" tabindex="0">' +
      '<div class="machine-top"><div class="machine-brand"><div class="android-icon">◉</div>' +
      '<div style="min-width:0"><div class="machine-name">' + escapeHtml(item.name) + '</div>' +
      '<div class="machine-version">Android ' + escapeHtml(item.android_version) + ' · 64-bit</div></div></div>' +
      '<span class="status ' + escapeHtml(item.status) + '">' + statusLabel(item.status) + '</span></div>' +
      '<div class="machine-preview"><div class="preview-phone">◉</div><span class="preview-label">PRIVATE ANDROID INSTANCE</span></div>' +
      '<div class="machine-meta"><div class="meta-box"><small>ADB LOCAL</small><strong>' + escapeHtml(item.adb_address) + '</strong></div>' +
      '<div class="meta-box"><small>INSTANCE ID</small><strong>' + escapeHtml(item.id.slice(0, 8).toUpperCase()) + '</strong></div></div>' +
      '<p class="machine-progress">' + escapeHtml(item.last_error || item.progress || "Sẵn sàng.") + '</p>' +
      '<div class="machine-actions">' +
      '<button class="button button-primary open-machine" data-id="' + escapeHtml(item.id) + '"' + (canOpen ? "" : " disabled") + '>' +
      (item.status === "running" ? "Mở màn hình ↗" : preparing ? "Đang chuẩn bị…" : item.status === "error" ? "Không khả dụng" : "Bật & mở máy") + '</button>' +
      (item.status === "running" ? '<button class="button button-outline stop-machine" data-id="' + escapeHtml(item.id) + '">Tắt</button>' : "") +
      '<button class="icon-button delete-machine" title="Xóa máy và dữ liệu" data-id="' + escapeHtml(item.id) + '"' + (canDelete ? "" : " disabled") + '>×</button>' +
      '</div></article>';
  }).join("");
}

async function refresh() {
  try {
    const [host, rows] = await Promise.all([api("/api/host"), api("/api/instances")]);
    hostData = host;
    instances = rows;
    renderHost();
    renderInstances();
  } catch (error) {
    elements.hostState.classList.remove("online");
    elements.hostState.innerHTML = "<i></i> Không kết nối host";
    showToast(error.message, true);
  }
}

function openCreate() {
  const next = "Android-" + String(instances.length + 1).padStart(2, "0");
  $("instanceName").value = next;
  elements.createDialog.showModal();
  $("instanceName").focus();
}

async function createMachine(event) {
  event.preventDefault();
  const name = $("instanceName").value.trim();
  const android_version = $("androidVersion").value;
  const submit = $("submitCreate");
  submit.disabled = true;
  submit.textContent = "Đang tạo…";
  try {
    const item = await api("/api/instances", {
      method: "POST",
      body: JSON.stringify({ name, android_version })
    });
    elements.createDialog.close();
    showToast("Đã thêm " + item.name + ". Android image đang được tải tự động.");
    await refresh();
  } catch (error) {
    showToast(error.message, true);
  } finally {
    submit.disabled = false;
    submit.textContent = "Tạo máy";
  }
}

async function openMachine(id) {
  try {
    await api("/api/instances/" + encodeURIComponent(id) + "/open", { method: "POST" });
    showToast("Đang khởi động Android. Màn hình sẽ mở trong cửa sổ scrcpy trên Linux.");
    await refresh();
  } catch (error) {
    showToast(error.message, true);
  }
}

async function stopMachine(id) {
  try {
    await api("/api/instances/" + encodeURIComponent(id) + "/stop", { method: "POST" });
    showToast("Đã tắt máy Android.");
    await refresh();
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteMachine(id) {
  const item = instances.find(row => row.id === id);
  if (!item) return;
  if (!confirm('Xóa "' + item.name + '" và toàn bộ dữ liệu Android của máy này? Thao tác này không thể hoàn tác.')) return;
  try {
    await api("/api/instances/" + encodeURIComponent(id), { method: "DELETE" });
    showToast("Đã xóa máy và dữ liệu riêng.");
    await refresh();
  } catch (error) {
    showToast(error.message, true);
  }
}

document.addEventListener("click", event => {
  const open = event.target.closest(".open-machine");
  const stop = event.target.closest(".stop-machine");
  const remove = event.target.closest(".delete-machine");
  const card = event.target.closest(".machine-card");
  if (open && !open.disabled) {
    openMachine(open.dataset.id);
    return;
  }
  if (stop) {
    stopMachine(stop.dataset.id);
    return;
  }
  if (remove && !remove.disabled) {
    deleteMachine(remove.dataset.id);
    return;
  }
  if (card && !event.target.closest("button")) {
    const item = instances.find(row => row.id === card.dataset.id);
    if (!item) return;
    if (item.status === "preparing") {
      showToast("Máy vẫn đang tải Android image. Chờ một chút rồi chạm lại.");
    } else if (item.status === "error") {
      showToast(item.last_error || "Máy đang có lỗi. Kiểm tra thông báo trên thẻ.", true);
    } else {
      openMachine(item.id);
    }
  }
});

document.addEventListener("keydown", event => {
  if (event.key !== "Enter" && event.key !== " ") return;
  const card = event.target.closest(".machine-card");
  if (!card || event.target !== card) return;
  event.preventDefault();
  const item = instances.find(row => row.id === card.dataset.id);
  if (!item) return;
  if (item.status === "preparing") showToast("Máy vẫn đang tải Android image. Chờ một chút rồi chạm lại.");
  else if (item.status === "error") showToast(item.last_error || "Máy đang có lỗi.", true);
  else openMachine(item.id);
});

["createButton", "heroCreate", "emptyCreate"].forEach(id => $(id).addEventListener("click", openCreate));
$("closeCreate").addEventListener("click", () => elements.createDialog.close());
$("cancelCreate").addEventListener("click", () => elements.createDialog.close());
elements.createForm.addEventListener("submit", createMachine);
$("setupButton").addEventListener("click", () => elements.setupDialog.showModal());
$("closeSetup").addEventListener("click", () => elements.setupDialog.close());
$("closeSetupDone").addEventListener("click", () => elements.setupDialog.close());
$("refreshButton").addEventListener("click", refresh);
$("copySetup").addEventListener("click", async () => {
  try {
    await navigator.clipboard.writeText("bash scripts/setup-host.sh");
    showToast("Đã sao chép lệnh thiết lập.");
  } catch {
    showToast("Không thể sao chép tự động. Hãy nhập: bash scripts/setup-host.sh", true);
  }
});
refresh();
setInterval(refresh, 3500);