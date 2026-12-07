/* Emark GM — Lógica de Frontend integrada con Backend Spring Boot */

const EMARK = {
  API_BASE_URL: "/api",
  IGV_RATE: 0.18,
  ENVIO_LOCAL: 25,
  ENVIO_PROVINCIA: 45,
  CART_KEY: "emark_gm_carrito",
  AUTH_TOKEN_KEY: "emark_token",
  AUTH_USER_KEY: "emark_user",
  WHATSAPP: "51999999999",
};

// ==========================================
// 0. ESTADOS DE PEDIDO Y SEGUIMIENTO
// ==========================================
const ORDER_FLOW = ["PENDIENTE", "CONFIRMADO", "EN_PREPARACION", "EN_CAMINO", "ENTREGADO"];

const ORDER_STATUS = {
  PENDIENTE: {
    label: "Pedido recibido",
    short: "Pendiente",
    icon: "🧾",
    tone: "pending",
    progress: 8,
    hint: "Estamos validando el pago y los datos del pedido.",
  },
  CONFIRMADO: {
    label: "Pago confirmado",
    short: "Confirmado",
    icon: "✅",
    tone: "confirmed",
    progress: 28,
    hint: "Pago aprobado. Tu pedido entrará a preparación.",
  },
  EN_PREPARACION: {
    label: "En preparación",
    short: "Preparando",
    icon: "📦",
    tone: "preparing",
    progress: 50,
    hint: "Estamos verificando, embalando y rotulando tus repuestos.",
  },
  EN_CAMINO: {
    label: "En camino",
    short: "En ruta",
    icon: "🚚",
    tone: "ontheway",
    progress: 76,
    hint: "Tu pedido salió del almacén y el conductor está en ruta.",
  },
  ENTREGADO: {
    label: "Entregado",
    short: "Entregado",
    icon: "🏁",
    tone: "delivered",
    progress: 100,
    hint: "El pedido llegó a su destino. ¡Gracias por tu compra!",
  },
  CANCELADO: {
    label: "Cancelado",
    short: "Cancelado",
    icon: "✕",
    tone: "cancelled",
    progress: 0,
    hint: "Este pedido fue cancelado y el stock fue devuelto al inventario.",
  },
};

const ORDER_CANCEL_REASONS = [
  "Ya no necesito el pedido",
  "Pedido duplicado",
  "Elegí el repuesto equivocado",
  "Problema con la dirección de entrega",
  "Otro motivo",
];

// Variable global de productos cargados
let productos = [];

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#039;");
}

function normalizeOrderState(estado) {
  const value = String(estado || "PENDIENTE").toUpperCase().replace(/\s+/g, "_");
  return value === "COMPLETADO" ? "ENTREGADO" : value;
}

function orderStatus(estado) {
  const key = normalizeOrderState(estado);
  return ORDER_STATUS[key] || ORDER_STATUS.PENDIENTE;
}

function formatDateTime(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("es-PE", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

function formatShortDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("es-PE", {
    day: "2-digit",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);
}

function orderItemCount(order) {
  return (order?.detalles || []).reduce((sum, detalle) => sum + (Number(detalle.cantidad) || 0), 0);
}

function productById(id) {
  return productos.find((producto) => producto.id === id);
}

function orderItemsSummary(order) {
  return (order?.detalles || []).map((detalle) => {
    const producto = productById(detalle.productoId);
    return {
      nombre: producto ? producto.nombre : `Producto #${detalle.productoId}`,
      imagen: producto ? producto.imagen : "imagenes/FILTRO DE ACEITE.jpg",
      cantidad: Number(detalle.cantidad) || 0,
      precioUnitario: Number(detalle.precioUnitario) || 0,
    };
  });
}

function canClientCancel(order) {
  return ["PENDIENTE", "CONFIRMADO", "EN_PREPARACION"].includes(normalizeOrderState(order.estado));
}

function canAdminCancel(order) {
  return !["ENTREGADO", "CANCELADO"].includes(normalizeOrderState(order.estado));
}

function authHeaders(extra = {}) {
  const token = getAuthToken();
  return {
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...extra,
  };
}

async function readApiError(res) {
  try {
    const data = await res.json();
    return data.error || data.message || `Error HTTP ${res.status}`;
  } catch {
    try {
      return (await res.text()) || `Error HTTP ${res.status}`;
    } catch {
      return `Error HTTP ${res.status}`;
    }
  }
}

async function fetchMyOrders() {
  const res = await fetch(`${EMARK.API_BASE_URL}/pedidos/mis-pedidos`, {
    headers: authHeaders(),
  });
  if (!res.ok) throw new Error(await readApiError(res));
  return res.json();
}

async function fetchAllOrdersFromAPI() {
  const res = await fetch(`${EMARK.API_BASE_URL}/pedidos`, {
    headers: authHeaders(),
  });
  if (!res.ok) throw new Error(await readApiError(res));
  return res.json();
}

async function fetchOrderFromAPI(id) {
  const res = await fetch(`${EMARK.API_BASE_URL}/pedidos/${id}`, {
    headers: authHeaders(),
  });
  if (!res.ok) throw new Error(await readApiError(res));
  return res.json();
}

async function updateOrderStateInAPI(id, estado, comentario) {
  const res = await fetch(`${EMARK.API_BASE_URL}/pedidos/${id}/estado`, {
    method: "PATCH",
    headers: authHeaders({ "Content-Type": "application/json" }),
    body: JSON.stringify({ estado, comentario }),
  });
  if (!res.ok) throw new Error(await readApiError(res));
  return res.json();
}

async function cancelOrderInAPI(id, motivo) {
  const res = await fetch(`${EMARK.API_BASE_URL}/pedidos/${id}/cancelar`, {
    method: "POST",
    headers: authHeaders({ "Content-Type": "application/json" }),
    body: JSON.stringify({ motivo }),
  });
  if (!res.ok) throw new Error(await readApiError(res));
  return res.json();
}

// ==========================================
// 1. MANEJO DE AUTENTICACIÓN (JWT & SESIÓN)
// ==========================================
function getAuthToken() {
  return localStorage.getItem(EMARK.AUTH_TOKEN_KEY);
}

function decodificarPayloadJwt(token) {
  try {
    const parte = String(token || "").split(".")[1];
    if (!parte) return null;
    const base64 = parte.replace(/-/g, "+").replace(/_/g, "/");
    return JSON.parse(atob(base64));
  } catch {
    return null;
  }
}

function tokenExpirado(token) {
  const payload = decodificarPayloadJwt(token);
  if (!payload || !payload.exp) return false;
  return payload.exp * 1000 <= Date.now();
}

// Limpia la sesión local sin recargar la página (para sesiones vencidas).
function cerrarSesionLocal() {
  localStorage.removeItem(EMARK.AUTH_TOKEN_KEY);
  localStorage.removeItem(EMARK.AUTH_USER_KEY);
  renderAuthNav();
}

function verificarSesionLocal() {
  const token = getAuthToken();
  if (token && tokenExpirado(token)) {
    cerrarSesionLocal();
    showToast("Tu sesión expiró. Inicia sesión nuevamente.");
  }
}

function getCurrentUser() {
  try {
    const raw = localStorage.getItem(EMARK.AUTH_USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function saveAuthSession(token, user) {
  localStorage.setItem(EMARK.AUTH_TOKEN_KEY, token);
  localStorage.setItem(EMARK.AUTH_USER_KEY, JSON.stringify(user));
  renderAuthNav();
}

function logout() {
  localStorage.removeItem(EMARK.AUTH_TOKEN_KEY);
  localStorage.removeItem(EMARK.AUTH_USER_KEY);
  showToast("Sesión cerrada correctamente");
  setTimeout(() => {
    window.location.href = "index.html";
  }, 600);
}

// Inyección del modal de Login / Registro dinámicamente si no existe
function ensureAuthModalInDOM() {
  if (document.getElementById("authModal")) return;

  const modalHtml = `
  <div class="modal fade" id="authModal" tabindex="-1" aria-labelledby="authModalLabel" aria-hidden="true">
    <div class="modal-dialog modal-dialog-centered">
      <div class="modal-content shadow-lg border-0">
        <div class="modal-header border-0 pb-0">
          <ul class="nav nav-pills w-100" id="authTab" role="tablist">
            <li class="nav-item flex-fill text-center" role="presentation">
              <button class="nav-link active w-100 fw-bold" id="tab-login" data-bs-toggle="pill" data-bs-target="#panel-login" type="button" role="tab">Iniciar Sesión</button>
            </li>
            <li class="nav-item flex-fill text-center" role="presentation">
              <button class="nav-link w-100 fw-bold" id="tab-register" data-bs-toggle="pill" data-bs-target="#panel-register" type="button" role="tab">Crear Cuenta</button>
            </li>
          </ul>
          <button type="button" class="btn-close ms-2" data-bs-dismiss="modal" aria-label="Cerrar"></button>
        </div>
        <div class="modal-body p-4">
          <div class="tab-content" id="authTabContent">
            <!-- Formulario de Login -->
            <div class="tab-pane fade show active" id="panel-login" role="tabpanel">
              <form id="form-login">
                <div class="mb-3">
                  <label class="form-label small fw-semibold" for="login-email">Correo Electrónico</label>
                  <input type="email" class="form-control" id="login-email" placeholder="ejemplo@correo.com" required>
                </div>
                <div class="mb-3">
                  <label class="form-label small fw-semibold" for="login-password">Contraseña</label>
                  <div class="input-group">
                    <input type="password" class="form-control" id="login-password" placeholder="••••••••" required>
                    <button class="btn btn-outline-secondary" type="button" id="toggle-login-password" title="Mostrar/Ocultar contraseña" style="border-color: #ced4da;">
                      👁️
                    </button>
                  </div>
                </div>
                <div class="alert alert-info py-2 small mb-3">
                  <strong>Cuentas demo de prueba:</strong><br>
                  • <em>Admin:</em> admin@emarkgm.com / admin123<br>
                  • <em>Cliente:</em> cliente@emarkgm.com / cliente123
                </div>
                <div class="d-grid">
                  <button type="submit" class="btn btn-emark py-2" id="btn-submit-login">Ingresar a Emark GM</button>
                </div>
              </form>
            </div>

            <!-- Formulario de Registro -->
            <div class="tab-pane fade" id="panel-register" role="tabpanel">
              <form id="form-register">
                <div class="mb-3">
                  <label class="form-label small fw-semibold" for="reg-name">Nombre Completo o Empresa</label>
                  <input type="text" class="form-control" id="reg-name" placeholder="Juan Pérez o Minera SAC" required>
                </div>
                <div class="mb-3">
                  <label class="form-label small fw-semibold" for="reg-email">Correo Electrónico</label>
                  <input type="email" class="form-control" id="reg-email" placeholder="cliente@correo.com" required>
                </div>
                <div class="mb-3">
                  <label class="form-label small fw-semibold" for="reg-password">Contraseña</label>
                  <div class="input-group">
                    <input type="password" class="form-control" id="reg-password" minlength="6" placeholder="Mínimo 6 caracteres" required>
                    <button class="btn btn-outline-secondary" type="button" id="toggle-reg-password" title="Mostrar/Ocultar contraseña" style="border-color: #ced4da;">
                      👁️
                    </button>
                  </div>
                </div>
                <div class="mb-3">
                  <label class="form-label small fw-semibold" for="reg-role">Tipo de Cuenta</label>
                  <select class="form-select" id="reg-role">
                    <option value="ROLE_COMPRADOR">Cliente / Comprador</option>
                    <option value="ROLE_ADMINISTRADOR">Administrador (Demostración)</option>
                  </select>
                </div>
                <div class="d-grid">
                  <button type="submit" class="btn btn-emark py-2" id="btn-submit-register">Registrarme</button>
                </div>
              </form>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>`;
  document.body.insertAdjacentHTML("beforeend", modalHtml);

  // Botones para alternar visibilidad de contraseña (ver/ocultar)
  const setupTogglePassword = (btnId, inputId) => {
    const btn = document.getElementById(btnId);
    const input = document.getElementById(inputId);
    if (btn && input) {
      btn.addEventListener("click", () => {
        const isPassword = input.type === "password";
        input.type = isPassword ? "text" : "password";
        btn.textContent = isPassword ? "🙈" : "👁️";
      });
    }
  };
  setupTogglePassword("toggle-login-password", "login-password");
  setupTogglePassword("toggle-reg-password", "reg-password");

  // Listeners de submit
  document.getElementById("form-login")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    const correo = document.getElementById("login-email").value.trim();
    const contrasena = document.getElementById("login-password").value;
    const btn = document.getElementById("btn-submit-login");

    try {
      btn.disabled = true;
      btn.textContent = "Verificando...";
      const res = await fetch(`${EMARK.API_BASE_URL}/autenticacion/iniciar-sesion`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ correo, contrasena }),
      });

      if (!res.ok) {
        const errorMsg = await res.text();
        throw new Error(errorMsg || "Error al iniciar sesión");
      }

      const data = await res.json();
      saveAuthSession(data.token, { id: data.id, nombre: data.nombre, correo: data.correo, rol: data.rol });
      
      const modalInstance = bootstrap.Modal.getInstance(document.getElementById("authModal"));
      if (modalInstance) modalInstance.hide();
      showToast(`¡Bienvenido de nuevo, ${data.nombre}!`);

      if (data.rol === "ROLE_ADMINISTRADOR" && !window.location.pathname.includes("admin.html")) {
        setTimeout(() => { window.location.href = "admin.html"; }, 800);
      } else {
        setTimeout(() => { window.location.reload(); }, 600);
      }
    } catch (err) {
      showToast(err.message);
    } finally {
      btn.disabled = false;
      btn.textContent = "Ingresar a Emark GM";
    }
  });

  document.getElementById("form-register")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    const nombre = document.getElementById("reg-name").value.trim();
    const correo = document.getElementById("reg-email").value.trim();
    const contrasena = document.getElementById("reg-password").value;
    const rol = document.getElementById("reg-role").value;
    const btn = document.getElementById("btn-submit-register");

    try {
      btn.disabled = true;
      btn.textContent = "Registrando...";
      const res = await fetch(`${EMARK.API_BASE_URL}/autenticacion/registro`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ nombre, correo, contrasena, rol }),
      });

      if (!res.ok) {
        const errorMsg = await res.text();
        throw new Error(errorMsg || "Error en el registro");
      }

      const data = await res.json();
      saveAuthSession(data.token, { id: data.id, nombre: data.nombre, correo: data.correo, rol: data.rol });

      const modalInstance = bootstrap.Modal.getInstance(document.getElementById("authModal"));
      if (modalInstance) modalInstance.hide();
      showToast(`¡Cuenta creada con éxito! Bienvenido, ${data.nombre}`);

      setTimeout(() => { window.location.reload(); }, 700);
    } catch (err) {
      showToast(err.message);
    } finally {
      btn.disabled = false;
      btn.textContent = "Registrarme";
    }
  });
}

// Renderiza en la barra de navegación el estado del usuario
function renderAuthNav() {
  const container = document.getElementById("auth-nav-container");
  if (!container) return;

  const user = getCurrentUser();
  if (user) {
    const isAdmin = user.rol === "ROLE_ADMINISTRADOR";
    container.innerHTML = `
      <div class="dropdown">
        <button class="btn btn-sm btn-auth-header dropdown-toggle d-flex align-items-center gap-1" type="button" data-bs-toggle="dropdown">
          <span>👤 ${user.nombre.split(" ")[0]} (${isAdmin ? "Admin" : "Cliente"})</span>
        </button>
        <ul class="dropdown-menu dropdown-menu-end shadow">
          <li><h6 class="dropdown-header">${user.correo}</h6></li>
          <li><a class="dropdown-item" href="cuenta.html">📦 Mi cuenta y pedidos</a></li>
          ${isAdmin ? '<li><a class="dropdown-item text-primary fw-bold" href="admin.html">⚙ Panel Admin</a></li>' : ''}
          <li><a class="dropdown-item" href="carrito.html">🛒 Mis Compras / Carrito</a></li>
          <li><hr class="dropdown-divider"></li>
          <li><button class="dropdown-item text-danger" onclick="logout()">Cerrar Sesión</button></li>
        </ul>
      </div>
    `;
  } else {
    container.innerHTML = `
      <button class="btn btn-sm btn-auth-header" data-bs-toggle="modal" data-bs-target="#authModal">
        Ingresar / Registro
      </button>
    `;
  }
}

// ==========================================
// 2. SERVICIOS Y CONSUMO DE API REST
// ==========================================
async function fetchProductsFromAPI() {
  try {
    const res = await fetch(`${EMARK.API_BASE_URL}/productos`);
    if (!res.ok) throw new Error("Error consultando el backend");
    const data = await res.json();
    // Normalizar modelo backend a la estructura usada en UI
    productos = data.map((p) => ({
      id: p.id,
      nombre: p.nombre,
      precio: Number(p.precio),
      stock: p.stock,
      categoriaId: p.categoriaId,
      categoria: mapCategoryName(p.categoriaId),
      marca: p.marca,
      maquinaria: p.maquinaria,
      imagen: p.urlImagen || "imagenes/FILTRO DE ACEITE.jpg",
      descripcion: p.descripcion || "",
      specs: p.especificaciones ? p.especificaciones.split(",").map(s => s.trim()) : [],
    }));
    return productos;
  } catch (err) {
    console.warn("Backend no disponible o error de red:", err);
    return [];
  }
}

function mapCategoryName(id) {
  const map = {
    1: "Filtros", 2: "Bombas", 3: "Kits", 4: "Hidráulica",
    5: "Transmisión", 6: "Sensores", 7: "Motor", 8: "Dirección",
    9: "Estructura", 10: "Fijación"
  };
  return map[id] || "Repuestos";
}

// ==========================================
// 3. LÓGICA DE CARRITO Y COTIZACIÓN
// ==========================================
function formatSoles(amount) {
  return `S/ ${Number(amount).toFixed(2)}`;
}

function getCart() {
  try {
    const raw = localStorage.getItem(EMARK.CART_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch {
    return [];
  }
}

function saveCart(items) {
  localStorage.setItem(EMARK.CART_KEY, JSON.stringify(items));
  updateCartBadge();
}

function cartItemCount() {
  return getCart().reduce((sum, line) => sum + line.cantidad, 0);
}

function addToCart(idProducto, cantidad = 1) {
  const product = productos.find((p) => p.id === idProducto);
  if (!product) return false;
  const qty = Math.max(1, Math.min(cantidad, product.stock));
  const cart = getCart();
  const existing = cart.find((l) => l.id === idProducto);
  if (existing) {
    existing.cantidad = Math.min(product.stock, existing.cantidad + qty);
  } else {
    cart.push({
      id: product.id,
      nombre: product.nombre,
      precio: product.precio,
      imagen: product.imagen,
      cantidad: qty,
      stock: product.stock,
    });
  }
  saveCart(cart);
  return true;
}

function setCartQuantity(idProducto, cantidad) {
  const cart = getCart();
  const line = cart.find((l) => l.id === idProducto);
  if (!line) return;
  if (cantidad <= 0) {
    removeFromCart(idProducto);
    return;
  }
  line.cantidad = Math.min(line.stock, cantidad);
  saveCart(cart);
}

function removeFromCart(idProducto) {
  const cart = getCart().filter((l) => l.id !== idProducto);
  saveCart(cart);
}

function clearCart() {
  saveCart([]);
}

function cartSubtotal() {
  return getCart().reduce((sum, line) => sum + line.precio * line.cantidad, 0);
}

function calculateOrderTotals(subtotal, envioTipo, discount = 0) {
  const subAfterDiscount = Math.max(0, subtotal - discount);
  const igv = subAfterDiscount * EMARK.IGV_RATE;
  let costoEnvio = 0;
  if (envioTipo === "local") costoEnvio = EMARK.ENVIO_LOCAL;
  if (envioTipo === "provincia") costoEnvio = EMARK.ENVIO_PROVINCIA;
  const total = subAfterDiscount + igv + costoEnvio;
  return { sub: subAfterDiscount, igv, costoEnvio, total };
}

function updateCartBadge() {
  const badges = document.querySelectorAll("[data-cart-count]");
  const count = cartItemCount();
  badges.forEach((el) => {
    el.textContent = count;
  });
}

function showToast(message) {
  let toastContainer = document.getElementById("toast-container");
  if (!toastContainer) {
    toastContainer = document.createElement("div");
    toastContainer.id = "toast-container";
    toastContainer.className = "toast-container position-fixed bottom-0 end-0 p-3";
    toastContainer.style.zIndex = "1100";
    document.body.appendChild(toastContainer);
  }
  const id = `toast-${Date.now()}`;
  const el = document.createElement("div");
  el.className = "toast align-items-center text-bg-dark border-0";
  el.id = id;
  el.setAttribute("role", "alert");
  el.setAttribute("aria-live", "assertive");
  el.setAttribute("aria-atomic", "true");
  el.innerHTML = `
    <div class="d-flex">
      <div class="toast-body">${message}</div>
      <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast" aria-label="Cerrar"></button>
    </div>
  `;
  toastContainer.appendChild(el);
  const toast = new bootstrap.Toast(el, { delay: 3500 });
  toast.show();
  el.addEventListener("hidden.bs.toast", () => el.remove());
}

// ==========================================
// 4. VISTA: INICIO (HOME)
// ==========================================
async function initHomeFeatured() {
  await fetchProductsFromAPI();
  const grid = document.getElementById("featured-products-grid");
  if (!grid) return;
  const featured = productos.slice(0, 6);
  grid.innerHTML = featured
    .map(
      (p) => `
    <div class="col-md-6 col-lg-4">
      <div class="product-card card h-100 shadow-sm border-0">
        <div class="product-card-img-wrap">
          <img src="${p.imagen}" class="card-img-top" alt="${p.nombre}" onerror="this.src='imagenes/FILTRO DE ACEITE.jpg'">
          <span class="badge badge-brand">${p.marca}</span>
        </div>
        <div class="card-body d-flex flex-column p-4">
          <p class="product-category text-muted small text-uppercase mb-1">${p.categoria} · ${p.maquinaria}</p>
          <h3 class="card-title h5 mb-2">${p.nombre}</h3>
          <p class="product-desc small text-muted flex-grow-1">${p.descripcion}</p>
          <div class="product-pricing d-flex justify-content-between align-items-baseline mt-3 pt-3 border-top">
            <span class="product-price fs-4 fw-bold text-dark">${formatSoles(p.precio)}</span>
            <span class="small text-muted">Stock: ${p.stock}</span>
          </div>
          <button type="button" class="btn btn-emark mt-3 w-100" data-add-cart="${p.id}">
            Agregar al carrito
          </button>
        </div>
      </div>
    </div>
  `
    )
    .join("");

  grid.querySelectorAll("[data-add-cart]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const id = Number(btn.getAttribute("data-add-cart"));
      if (addToCart(id, 1)) {
        showToast("Producto agregado al carrito");
      }
    });
  });
}

// ==========================================
// 5. VISTA: CATÁLOGO
// ==========================================
async function initCatalogPage() {
  await fetchProductsFromAPI();
  const grid = document.getElementById("catalog-grid");
  const countEl = document.getElementById("catalog-count");
  const filterCat = document.getElementById("filter-category");
  const filterBrand = document.getElementById("filter-brand");
  const filterMach = document.getElementById("filter-machinery");
  const searchInput = document.getElementById("catalog-search");
  const sortSelect = document.getElementById("catalog-sort");

  function getFiltered() {
    let list = [...productos];
    const cat = filterCat?.value || "";
    const brand = filterBrand?.value || "";
    const mach = filterMach?.value || "";
    const q = (searchInput?.value || "").toLowerCase().trim();

    if (cat) list = list.filter((p) => p.categoria.toLowerCase() === cat.toLowerCase());
    if (brand) list = list.filter((p) => p.marca.toLowerCase() === brand.toLowerCase());
    if (mach) list = list.filter((p) => p.maquinaria.toLowerCase() === mach.toLowerCase());
    if (q) {
      list = list.filter(
        (p) =>
          p.nombre.toLowerCase().includes(q) ||
          p.marca.toLowerCase().includes(q) ||
          p.maquinaria.toLowerCase().includes(q) ||
          p.descripcion.toLowerCase().includes(q)
      );
    }

    const sort = sortSelect?.value;
    if (sort === "price-asc") list.sort((a, b) => a.precio - b.precio);
    if (sort === "price-desc") list.sort((a, b) => b.precio - a.precio);
    if (sort === "name-asc") list.sort((a, b) => a.nombre.localeCompare(b.nombre));

    return list;
  }

  function render() {
    const items = getFiltered();
    if (countEl) countEl.textContent = `${items.length} productos`;
    if (!grid) return;
    if (!items.length) {
      grid.innerHTML = `<div class="col-12 text-center py-5 text-muted">No se encontraron repuestos con los filtros seleccionados.</div>`;
      return;
    }

    grid.innerHTML = items
      .map(
        (p) => `
      <div class="col-sm-6 col-lg-4">
        <div class="product-card card h-100 shadow-sm border-0">
          <div class="product-card-img-wrap">
            <img src="${p.imagen}" class="card-img-top" alt="${p.nombre}" onerror="this.src='imagenes/FILTRO DE ACEITE.jpg'">
            <span class="badge badge-brand">${p.marca}</span>
          </div>
          <div class="card-body d-flex flex-column p-4">
            <p class="product-category text-muted small text-uppercase mb-1">${p.categoria} · ${p.maquinaria}</p>
            <h3 class="card-title h5 mb-2">${p.nombre}</h3>
            <p class="product-desc small text-muted flex-grow-1">${p.descripcion}</p>
            <div class="product-pricing d-flex justify-content-between align-items-baseline mt-3 pt-3 border-top">
              <span class="product-price fs-4 fw-bold text-dark">${formatSoles(p.precio)}</span>
              <span class="small text-muted">Stock: ${p.stock}</span>
            </div>
            <div class="d-flex gap-2 mt-3">
              <button type="button" class="btn btn-outline-secondary flex-grow-1" data-quickview="${p.id}">Detalles</button>
              <button type="button" class="btn btn-emark flex-grow-1" data-add-cart="${p.id}">Agregar</button>
            </div>
          </div>
        </div>
      </div>
    `
      )
      .join("");

    grid.querySelectorAll("[data-add-cart]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = Number(btn.getAttribute("data-add-cart"));
        if (addToCart(id, 1)) showToast("Producto agregado al carrito");
      });
    });

    grid.querySelectorAll("[data-quickview]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = Number(btn.getAttribute("data-quickview"));
        openQuickview(id);
      });
    });
  }

  [filterCat, filterBrand, filterMach, sortSelect].forEach((el) => {
    el?.addEventListener("change", render);
  });
  searchInput?.addEventListener("input", render);

  const params = new URLSearchParams(window.location.search);
  const qParam = params.get("q");
  if (qParam && searchInput) {
    searchInput.value = qParam;
  }

  render();
}

function openQuickview(idProducto) {
  const p = productos.find((x) => x.id === idProducto);
  if (!p) return;
  const modalEl = document.getElementById("quickviewModal");
  if (!modalEl) return;
  modalEl.querySelector("[data-qv-title]").textContent = p.nombre;
  modalEl.querySelector("[data-qv-brand]").textContent = `${p.marca} · ${p.maquinaria}`;
  modalEl.querySelector("[data-qv-category]").textContent = p.categoria;
  modalEl.querySelector("[data-qv-price]").textContent = formatSoles(p.precio);
  modalEl.querySelector("[data-qv-desc]").textContent = p.descripcion;
  modalEl.querySelector("[data-qv-img]").src = p.imagen;
  const specsEl = modalEl.querySelector("[data-qv-specs]");
  if (specsEl) {
    specsEl.innerHTML = (p.specs || []).map((s) => `<li>${s}</li>`).join("");
  }
  const addBtn = modalEl.querySelector("[data-qv-add]");
  if (addBtn) {
    addBtn.onclick = () => {
      const qInput = modalEl.querySelector("#qv-qty");
      const qty = qInput ? Number(qInput.value) || 1 : 1;
      addToCart(p.id, qty);
      showToast(`${p.nombre} agregado al carrito`);
      bootstrap.Modal.getInstance(modalEl)?.hide();
    };
  }
  new bootstrap.Modal(modalEl).show();
}

// ==========================================
// 6. VISTA: CARRITO Y CHECKOUT SIMULADO
// ==========================================
function initCartPage() {
  const listEl = document.getElementById("cart-items-list");
  const emptyEl = document.getElementById("cart-empty-message");
  const subtotalEl = document.getElementById("order-subtotal");
  const igvEl = document.getElementById("order-igv");
  const shippingEl = document.getElementById("order-shipping");
  const totalEl = document.getElementById("order-total");
  const sumSubEl = document.getElementById("summary-subtotal");
  const sumIgvEl = document.getElementById("summary-igv");
  const sumShipEl = document.getElementById("summary-shipping");
  const sumTotalEl = document.getElementById("summary-total");
  const couponInput = document.getElementById("coupon-code");

  let discount = 0;

  // Si hay usuario logueado, prellenar campos
  const user = getCurrentUser();
  if (user) {
    const inputNombre = document.getElementById("cliente-nombre");
    if (inputNombre && !inputNombre.value) inputNombre.value = user.nombre;
  }

  function getShippingType() {
    const r = document.querySelector('input[name="envio"]:checked');
    return r ? r.value : "local";
  }

  function renderSummary() {
    const sub = cartSubtotal();
    const envioTipo = getShippingType();
    const totals = calculateOrderTotals(sub, envioTipo, discount);

    const txtSub = formatSoles(totals.sub);
    const txtIgv = formatSoles(totals.igv);
    const txtShip = formatSoles(totals.costoEnvio);
    const txtTot = formatSoles(totals.total);

    if (subtotalEl) subtotalEl.textContent = txtSub;
    if (igvEl) igvEl.textContent = txtIgv;
    if (shippingEl) shippingEl.textContent = txtShip;
    if (totalEl) totalEl.textContent = txtTot;
    if (sumSubEl) sumSubEl.textContent = txtSub;
    if (sumIgvEl) sumIgvEl.textContent = txtIgv;
    if (sumShipEl) sumShipEl.textContent = txtShip;
    if (sumTotalEl) sumTotalEl.textContent = txtTot;

    return totals;
  }

  function renderLines() {
    const cart = getCart();
    if (!listEl) return;
    if (!cart.length) {
      listEl.innerHTML = "";
      if (emptyEl) emptyEl.classList.remove("d-none");
      renderSummary();
      return;
    }
    if (emptyEl) emptyEl.classList.add("d-none");

    listEl.innerHTML = cart
      .map(
        (l) => `
      <div class="cart-line d-flex flex-wrap align-items-center justify-content-between gap-3 py-3 border-bottom">
        <div class="d-flex align-items-center gap-3">
          <img src="${l.imagen}" alt="${l.nombre}" class="rounded" style="width: 64px; height: 64px; object-fit: cover;" onerror="this.src='imagenes/FILTRO DE ACEITE.jpg'">
          <div>
            <h4 class="h6 mb-1">${l.nombre}</h4>
            <p class="small text-muted mb-0">${formatSoles(l.precio)} c/u</p>
          </div>
        </div>
        <div class="d-flex align-items-center gap-3">
          <div class="input-group input-group-sm" style="width: 120px;">
            <button class="btn btn-outline-secondary" type="button" data-qty-dec="${l.id}">−</button>
            <input type="number" class="form-control text-center" value="${l.cantidad}" min="1" max="${l.stock}" data-qty-input="${l.id}">
            <button class="btn btn-outline-secondary" type="button" data-qty-inc="${l.id}">+</button>
          </div>
          <span class="fw-bold" style="min-width: 90px; text-align: right;">${formatSoles(l.precio * l.cantidad)}</span>
          <button type="button" class="btn btn-link text-danger p-0 ms-2" data-remove="${l.id}" title="Eliminar">✕</button>
        </div>
      </div>
    `
      )
      .join("");

    listEl.querySelectorAll("[data-qty-dec]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = Number(btn.getAttribute("data-qty-dec"));
        const line = getCart().find((x) => x.id === id);
        if (line) setCartQuantity(id, line.cantidad - 1);
        renderLines();
      });
    });

    listEl.querySelectorAll("[data-qty-inc]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = Number(btn.getAttribute("data-qty-inc"));
        const line = getCart().find((x) => x.id === id);
        if (line) setCartQuantity(id, line.cantidad + 1);
        renderLines();
      });
    });

    listEl.querySelectorAll("[data-qty-input]").forEach((inp) => {
      inp.addEventListener("change", () => {
        const id = Number(inp.getAttribute("data-qty-input"));
        setCartQuantity(id, Number(inp.value));
        renderLines();
      });
    });

    listEl.querySelectorAll("[data-remove]").forEach((btn) => {
      btn.addEventListener("click", () => {
        removeFromCart(Number(btn.getAttribute("data-remove")));
        renderLines();
      });
    });

    renderSummary();
  }

  document.querySelectorAll('input[name="envio"]').forEach((el) => {
    el.addEventListener("change", renderSummary);
  });

  document.getElementById("apply-coupon")?.addEventListener("click", () => {
    const code = (couponInput?.value || "").trim().toUpperCase();
    if (code === "EMARK10") {
      discount = cartSubtotal() * 0.1;
      showToast("Cupón EMARK10 aplicado (−10%)");
    } else if (code) {
      discount = 0;
      showToast("Cupón no válido");
    } else {
      discount = 0;
    }
    renderSummary();
  });

  document.getElementById("btn-whatsapp")?.addEventListener("click", () => {
    const totals = renderSummary();
    const lines = getCart()
      .map((l) => `• ${l.nombre} x${l.cantidad} = ${formatSoles(l.precio * l.cantidad)}`)
      .join("\n");
    const text = encodeURIComponent(
      `Hola Emark GM, solicito cotización:\n\n${lines}\n\nSubtotal: ${formatSoles(totals.sub)}\nIGV: ${formatSoles(totals.igv)}\nEnvío: ${formatSoles(totals.costoEnvio)}\nTotal: ${formatSoles(totals.total)}`
    );
    window.open(`https://wa.me/${EMARK.WHATSAPP}?text=${text}`, "_blank");
  });

  // Finalizar compra (Conexión al Backend REST con Simulación)
  document.getElementById("btn-finalizar")?.addEventListener("click", async () => {
    const nombre = document.getElementById("cliente-nombre")?.value?.trim();
    const doc = document.getElementById("cliente-doc")?.value?.trim();
    const distrito = document.getElementById("cliente-distrito")?.value?.trim();
    const direccion = document.getElementById("cliente-direccion")?.value?.trim();

    if (!getCart().length) {
      showToast("Tu carrito está vacío");
      return;
    }
    if (!nombre || !doc || !distrito) {
      showToast("Completa los datos del cliente y facturación");
      return;
    }

    const token = getAuthToken();
    if (!token) {
      showToast("Por favor, inicia sesión para completar tu pedido");
      const authModal = new bootstrap.Modal(document.getElementById("authModal"));
      authModal.show();
      return;
    }

    const pago = document.querySelector('input[name="pago"]:checked')?.value || "transferencia";
    const envio = document.querySelector('input[name="envio"]:checked')?.value || "local";
    const totals = renderSummary();

    const checkoutData = {
      nombreCliente: nombre,
      documentoCliente: doc,
      tipoEntrega: envio,
      metodoPago: pago,
      direccion: `${distrito} - ${direccion}`,
      costoEnvio: totals.costoEnvio,
      subtotal: totals.sub,
      igv: totals.igv,
      total: totals.total,
      items: getCart().map((i) => ({
        productoId: i.id,
        cantidad: i.cantidad,
        precioUnitario: i.precio,
      })),
    };

    const btn = document.getElementById("btn-finalizar");
    try {
      btn.disabled = true;
      btn.textContent = "Procesando...";

      const res = await fetch(`${EMARK.API_BASE_URL}/pedidos`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${token}`,
        },
        body: JSON.stringify(checkoutData),
      });

      if (!res.ok) {
        const mensaje = await readApiError(res);
        if (res.status === 401 || res.status === 403) {
          cerrarSesionLocal();
          const authModal = document.getElementById("authModal");
          if (authModal) new bootstrap.Modal(authModal).show();
          throw new Error("Tu sesión expiró o no es válida. Inicia sesión nuevamente.");
        }
        throw new Error(mensaje || "No se pudo registrar la compra en el servidor");
      }

      const orderConfirm = await res.json();
      clearCart();

      // Mostrar modal de confirmación con datos simulados
      document.getElementById("pedido-id").textContent = `#${orderConfirm.idPedido}`;
      const trackingLink = document.getElementById("order-tracking-link");
      if (trackingLink) trackingLink.href = `cuenta.html?pedido=${orderConfirm.idPedido}`;
      const descModal = document.querySelector("#orderModal .modal-body p");
      if (descModal) {
        descModal.innerHTML = `
          <strong>${orderConfirm.mensaje}</strong><br><br>
          <div class="alert alert-success text-start small mb-0">
            ${orderConfirm.notificacionSimulada}
          </div>
        `;
      }

      const confirmModal = document.getElementById("orderModal");
      if (confirmModal) new bootstrap.Modal(confirmModal).show();

      renderLines();
    } catch (err) {
      showToast(err.message);
    } finally {
      btn.disabled = false;
      btn.textContent = "Finalizar compra";
    }
  });

  renderLines();
}

// ==========================================
// 6.1. SEGUIMIENTO DE PEDIDOS (CLIENTE Y ADMIN)
// ==========================================
const SIMULATED_DRIVERS = [
  { nombre: "Carlos Mendoza", unidad: "ABC-123", rating: "4.9" },
  { nombre: "Luis Ramírez", unidad: "EMK-458", rating: "4.8" },
  { nombre: "Miguel Torres", unidad: "GMX-902", rating: "5.0" },
];

function renderStatusStepper(estado) {
  const state = normalizeOrderState(estado);
  const currentIndex = ORDER_FLOW.indexOf(state);

  return ORDER_FLOW.map((key, index) => {
    const meta = ORDER_STATUS[key];
    let extraClass = "is-pending";
    if (state === "CANCELADO") extraClass = "is-muted";
    else if (index < currentIndex) extraClass = "is-done";
    else if (index === currentIndex) extraClass = "is-current";

    const dot = index < currentIndex && state !== "CANCELADO" ? "✓" : meta.icon;
    return `
      <div class="tracking-step ${extraClass}">
        <span class="tracking-step-dot">${dot}</span>
        <span class="tracking-step-label">${meta.short}</span>
      </div>
    `;
  }).join("");
}

function renderTimeline(order) {
  const history = (order.historial && order.historial.length)
    ? [...order.historial].reverse()
    : [{
        estado: normalizeOrderState(order.estado),
        fecha: order.fechaCreacion,
        comentario: orderStatus(order.estado).hint,
      }];

  return history.map((item, index) => {
    const meta = orderStatus(item.estado);
    return `
      <li class="tracking-timeline-item tone-${meta.tone} ${index === 0 ? "is-latest" : ""}">
        <span class="tracking-timeline-dot tone-${meta.tone}">${meta.icon}</span>
        <div class="tracking-timeline-body">
          <div class="d-flex justify-content-between align-items-start gap-2">
            <strong>${meta.label}${index === 0 ? ' <span class="tiny-pill">Actual</span>' : ""}</strong>
            <small class="text-muted text-nowrap">${formatDateTime(item.fecha)}</small>
          </div>
          <p class="small text-muted mb-0">${escapeHtml(item.comentario || meta.hint)}</p>
        </div>
      </li>
    `;
  }).join("");
}

function renderTrackingMap(order) {
  const state = normalizeOrderState(order.estado);
  const meta = orderStatus(state);
  const progress = state === "CANCELADO" ? 0 : meta.progress;
  const vehicleLeft = 12 + Math.min(progress, 100) * 0.7;
  const showVehicle = ["EN_CAMINO", "ENTREGADO"].includes(state);

  return `
    <div class="tracking-map ${state === "CANCELADO" ? "is-cancelled" : ""}">
      <div class="tracking-map-grid"></div>
      <svg class="tracking-map-route" viewBox="0 0 100 60" preserveAspectRatio="none" aria-hidden="true">
        <path d="M8,46 C24,20 39,56 54,32 S77,16 92,14" fill="none" stroke="rgba(245,124,0,.55)" stroke-width="2.4" stroke-dasharray="4 4" stroke-linecap="round"/>
      </svg>
      <span class="map-pin map-origin" title="Almacén Emark">🏭</span>
      <span class="map-pin map-destination" title="Destino">📍</span>
      ${showVehicle ? `<span class="map-vehicle" style="left:${vehicleLeft}%">${state === "ENTREGADO" ? "✓" : "🚚"}</span>` : ""}
      <div class="tracking-map-caption">
        <span class="live-dot"></span>
        ${state === "EN_CAMINO" ? "Ruta simulada en tiempo real" : state === "ENTREGADO" ? "Recorrido completado" : "Vista previa de la ruta de entrega"}
      </div>
    </div>
  `;
}

function renderDeliveryCard(order) {
  const state = normalizeOrderState(order.estado);
  const driver = SIMULATED_DRIVERS[Number(order.id || 0) % SIMULATED_DRIVERS.length];

  if (state === "EN_CAMINO") {
    return `
      <div class="courier-card">
        <div class="d-flex align-items-center gap-3">
          <div class="courier-avatar">${driver.nombre.split(" ").map(p => p[0]).join("").slice(0, 2)}</div>
          <div class="flex-grow-1">
            <span class="courier-eyebrow">Tu pedido va con</span>
            <h3 class="h6 mb-0">${driver.nombre}</h3>
            <p class="small text-muted mb-0">Unidad ${driver.unidad} · ★ ${driver.rating}</p>
          </div>
          <button type="button" class="btn btn-outline-secondary btn-sm rounded-circle" title="Llamar (simulado)" onclick="showToast('Llamada simulada al conductor')">📞</button>
        </div>
        <div class="courier-note mt-3">
          <span>🚚</span>
          <div><strong>El conductor está en ruta</strong><br><span class="small text-muted">Puedes seguir el avance desde el mapa y el historial.</span></div>
        </div>
      </div>
    `;
  }

  if (state === "ENTREGADO") {
    return `
      <div class="courier-card courier-card-delivered">
        <div class="d-flex align-items-center gap-3">
          <div class="courier-avatar">✓</div>
          <div>
            <span class="courier-eyebrow">Entrega completada</span>
            <h3 class="h6 mb-0">Pedido recibido</h3>
            <p class="small text-muted mb-0">${escapeHtml(order.nombreCliente || "Cliente")} · ${order.fechaEntregaEstimada ? formatDateTime(order.fechaEntregaEstimada) : "—"}</p>
          </div>
        </div>
      </div>
    `;
  }

  if (state === "CANCELADO") {
    const history = order.historial || [];
    const last = history[history.length - 1];
    return `
      <div class="courier-card courier-card-cancelled">
        <div class="d-flex align-items-center gap-3">
          <div class="courier-avatar">✕</div>
          <div>
            <span class="courier-eyebrow">Pedido cancelado</span>
            <h3 class="h6 mb-0">Sin entrega en curso</h3>
            <p class="small text-muted mb-0">${escapeHtml(last?.comentario || orderStatus("CANCELADO").hint)}</p>
          </div>
        </div>
      </div>
    `;
  }

  const warehouseLabel = state === "EN_PREPARACION" ? "Preparando tu pedido" : "Centro de distribución Emark";
  return `
    <div class="courier-card">
      <div class="d-flex align-items-center gap-3">
        <div class="courier-avatar">🏭</div>
        <div>
          <span class="courier-eyebrow">Punto de despacho</span>
          <h3 class="h6 mb-0">${warehouseLabel}</h3>
          <p class="small text-muted mb-0">Av. Nicolás Ayllón 1234 · Ate, Lima</p>
        </div>
      </div>
      <div class="courier-note mt-3">
        <span>📦</span>
        <div><strong>${order.transportista || "Emark Logística"}</strong><br><span class="small text-muted">${orderStatus(state).hint}</span></div>
      </div>
    </div>
  `;
}

function renderOrderItems(order) {
  const items = orderItemsSummary(order);
  if (!items.length) {
    return `<p class="small text-muted mb-0">Sin detalle de productos registrado.</p>`;
  }
  return items.map((item) => `
    <div class="tracking-item-row">
      <img src="${item.imagen}" alt="${escapeHtml(item.nombre)}" onerror="this.src='imagenes/FILTRO DE ACEITE.jpg'">
      <div class="flex-grow-1">
        <strong class="d-block small">${escapeHtml(item.nombre)}</strong>
        <span class="text-muted small">${item.cantidad} × ${formatSoles(item.precioUnitario)}</span>
      </div>
      <span class="small fw-bold">${formatSoles(item.cantidad * item.precioUnitario)}</span>
    </div>
  `).join("");
}

function renderOrderSummary(order) {
  return `
    <div class="tracking-summary">
      ${renderOrderItems(order)}
      <div class="tracking-totals">
        <div><span>Subtotal</span><span>${formatSoles(order.subtotal)}</span></div>
        <div><span>IGV (18%)</span><span>${formatSoles(order.igv)}</span></div>
        <div><span>Envío</span><span>${formatSoles(order.costoEnvio)}</span></div>
        <div class="fw-bold fs-6"><span>Total</span><span>${formatSoles(order.total)}</span></div>
      </div>
      <div class="tracking-meta-grid mt-3">
        <div><span>Entrega</span><strong>${order.tipoEntrega === "provincia" ? "Provincia · agencia" : "Lima · despacho local"}</strong></div>
        <div><span>Dirección</span><strong>${escapeHtml(order.direccion || "Por coordinar")}</strong></div>
        <div><span>Pago</span><strong>${escapeHtml((order.metodoPago || "—").toUpperCase())}</strong></div>
        <div><span>Documento</span><strong>${escapeHtml(order.documentoCliente || "—")}</strong></div>
      </div>
    </div>
  `;
}

function renderTrackingContent(order, options = {}) {
  const state = normalizeOrderState(order.estado);
  const meta = orderStatus(state);
  const progress = state === "CANCELADO" ? 0 : meta.progress;
  const title = state === "ENTREGADO" ? "Entregado" : "Entrega estimada";

  return `
    <div class="tracking-hero tone-${meta.tone}">
      <div class="d-flex flex-wrap justify-content-between align-items-start gap-3">
        <div>
          <span class="tracking-live ${state === "EN_CAMINO" ? "is-live" : ""}">
            <span class="pulse"></span> Seguimiento simulado
          </span>
          <h2 class="tracking-state-title">${meta.icon} ${meta.label}</h2>
          <p class="tracking-state-hint mb-0">${meta.hint}</p>
        </div>
        <div class="tracking-eta-card">
          <span>${title}</span>
          <strong>${formatDateTime(order.fechaEntregaEstimada)}</strong>
          <small>Código ${escapeHtml(order.codigoSeguimiento || "—")}</small>
        </div>
      </div>
      <div class="tracking-progress mt-4">
        <div class="tracking-progress-bar tone-${meta.tone}" style="width:${progress}%"></div>
      </div>
      <div class="tracking-steps mt-3">${renderStatusStepper(state)}</div>
    </div>

    <div class="row g-4 mt-1 mx-0">
      <div class="col-lg-7">
        ${renderTrackingMap(order)}
        <div class="tracking-section mt-4">
          <div class="d-flex justify-content-between align-items-center mb-3">
            <h3 class="h6 mb-0">Historial de la entrega</h3>
            <span class="small text-muted">${(order.historial || []).length || 1} actualización(es)</span>
          </div>
          <ul class="tracking-timeline">${renderTimeline(order)}</ul>
        </div>
      </div>
      <div class="col-lg-5">
        ${renderDeliveryCard(order)}
        <div class="tracking-section mt-4">
          <h3 class="h6 mb-3">Resumen del pedido</h3>
          ${renderOrderSummary(order)}
        </div>
        ${options.admin ? `
          <div class="tracking-section mt-4">
            <h3 class="h6 mb-3">Datos del cliente</h3>
            <div class="tracking-client-grid">
              <div><span>Cliente</span><strong>${escapeHtml(order.nombreCliente || "—")}</strong></div>
              <div><span>Documento</span><strong>${escapeHtml(order.documentoCliente || "—")}</strong></div>
              <div><span>Pedido creado</span><strong>${formatDateTime(order.fechaCreacion)}</strong></div>
              <div><span>Transportista</span><strong>${escapeHtml(order.transportista || "—")}</strong></div>
            </div>
          </div>
        ` : ""}
      </div>
    </div>

    ${options.admin ? "" : `
      <div class="tracking-actions mt-4">
        <button type="button" class="btn btn-outline-secondary" data-refresh-order>↻ Actualizar seguimiento</button>
        ${canClientCancel(order) ? `<button type="button" class="btn btn-outline-danger" data-cancel-order>Cancelar pedido</button>` : ""}
      </div>
    `}
  `;
}

// ---------- Modal de cancelación reutilizable ----------
let cancelModalOrder = null;
let cancelModalCallback = null;

function ensureCancelOrderModalInDOM() {
  if (document.getElementById("cancelOrderModal")) return;

  const html = `
    <div class="modal fade" id="cancelOrderModal" tabindex="-1" aria-hidden="true">
      <div class="modal-dialog modal-dialog-centered">
        <div class="modal-content border-0 shadow-lg">
          <form id="form-cancel-order">
            <div class="modal-header border-0 pb-0">
              <div>
                <span class="text-danger fw-semibold small text-uppercase">Cancelar pedido</span>
                <h2 class="h5 mb-0">Pedido <span id="cancel-order-target">#</span></h2>
              </div>
              <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Cerrar"></button>
            </div>
            <div class="modal-body">
              <div class="alert alert-warning small py-2">
                El stock de los repuestos volverá al inventario. Esta acción no se puede deshacer.
              </div>
              <label class="form-label small fw-semibold" for="cancel-order-reason">Motivo</label>
              <select class="form-select mb-3" id="cancel-order-reason">
                ${ORDER_CANCEL_REASONS.map((r) => `<option value="${escapeHtml(r)}">${escapeHtml(r)}</option>`).join("")}
              </select>
              <label class="form-label small fw-semibold" for="cancel-order-detail">Detalle adicional (opcional)</label>
              <textarea class="form-control" id="cancel-order-detail" rows="2" placeholder="Cuéntanos qué ocurrió..."></textarea>
            </div>
            <div class="modal-footer border-0 pt-0">
              <button type="button" class="btn btn-outline-secondary" data-bs-dismiss="modal">Conservar pedido</button>
              <button type="submit" class="btn btn-danger" id="btn-confirm-cancel-order">Confirmar cancelación</button>
            </div>
          </form>
        </div>
      </div>
    </div>
  `;
  document.body.insertAdjacentHTML("beforeend", html);

  document.getElementById("form-cancel-order").addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!cancelModalOrder) return;
    const reason = document.getElementById("cancel-order-reason").value;
    const detail = document.getElementById("cancel-order-detail").value.trim();
    const motivo = detail ? `${reason} - ${detail}` : reason;
    const btn = document.getElementById("btn-confirm-cancel-order");
    const order = cancelModalOrder;

    try {
      btn.disabled = true;
      btn.textContent = "Cancelando...";
      await cancelOrderInAPI(order.id, motivo);
      const modalEl = document.getElementById("cancelOrderModal");
      const modal = bootstrap.Modal.getInstance(modalEl);
      if (modal) {
        await new Promise((resolve) => {
          modalEl.addEventListener("hidden.bs.modal", resolve, { once: true });
          modal.hide();
        });
      }
      cancelModalOrder = null;
      showToast(`Pedido #${order.id} cancelado. Stock devuelto al inventario.`);
      const callback = cancelModalCallback;
      cancelModalCallback = null;
      if (callback) await callback();
    } catch (err) {
      showToast(err.message);
    } finally {
      btn.disabled = false;
      btn.textContent = "Confirmar cancelación";
    }
  });
}

function openCancelOrderModal(order, callback) {
  ensureCancelOrderModalInDOM();
  cancelModalOrder = order;
  cancelModalCallback = callback || null;
  document.getElementById("cancel-order-target").textContent = `#${order.id} · ${formatSoles(order.total)}`;
  document.getElementById("cancel-order-reason").value = ORDER_CANCEL_REASONS[0];
  document.getElementById("cancel-order-detail").value = "";
  bootstrap.Modal.getOrCreateInstance(document.getElementById("cancelOrderModal")).show();
}

function hideModalIfOpen(id) {
  return new Promise((resolve) => {
    const el = document.getElementById(id);
    const instance = el ? bootstrap.Modal.getInstance(el) : null;
    if (instance && el.classList.contains("show")) {
      el.addEventListener("hidden.bs.modal", resolve, { once: true });
      instance.hide();
    } else {
      resolve();
    }
  });
}

function requestCancelOrder(order, onDone) {
  (async () => {
    await hideModalIfOpen("trackingModal");
    await hideModalIfOpen("adminOrderModal");
    openCancelOrderModal(order, onDone);
  })();
}

// ---------- VISTA: MI CUENTA ----------
let cuentaOrders = [];
let accountFilter = "TODOS";
let accountSearch = "";
let currentTrackingOrder = null;

function renderAccountProfile(user) {
  const initials = (user.nombre || "U").split(" ").filter(Boolean).map((p) => p[0]).join("").slice(0, 2).toUpperCase();
  const avatar = document.getElementById("account-avatar");
  if (avatar) avatar.textContent = initials || "U";
  const name = document.getElementById("account-name");
  if (name) name.textContent = user.nombre || "Cliente Emark";
  const email = document.getElementById("account-email");
  if (email) email.textContent = user.correo || "";
  const role = document.getElementById("account-role");
  if (role) role.textContent = user.rol === "ROLE_ADMINISTRADOR" ? "Administrador" : "Cliente / Comprador";
}

function renderAccountStats() {
  const active = cuentaOrders.filter((o) => !["ENTREGADO", "CANCELADO"].includes(normalizeOrderState(o.estado))).length;
  const delivered = cuentaOrders.filter((o) => normalizeOrderState(o.estado) === "ENTREGADO").length;
  const spent = cuentaOrders
    .filter((o) => normalizeOrderState(o.estado) !== "CANCELADO")
    .reduce((sum, o) => sum + Number(o.total || 0), 0);

  const setText = (id, value) => {
    const el = document.getElementById(id);
    if (el) el.textContent = value;
  };
  setText("account-stat-total", cuentaOrders.length);
  setText("account-stat-active", active);
  setText("account-stat-delivered", delivered);
  setText("account-stat-spent", formatSoles(spent));

  document.querySelectorAll("[data-order-filter]").forEach((btn) => {
    const filter = btn.getAttribute("data-order-filter");
    const count = filter === "TODOS"
      ? cuentaOrders.length
      : filter === "EN_CURSO"
        ? active
        : filter === "ENTREGADO"
          ? delivered
          : cuentaOrders.filter((o) => normalizeOrderState(o.estado) === filter).length;
    const badge = btn.querySelector("[data-filter-count]");
    if (badge) badge.textContent = count;
    btn.classList.toggle("active", filter === accountFilter);
  });
}

function renderOrderCard(order) {
  const state = normalizeOrderState(order.estado);
  const meta = orderStatus(state);
  const items = orderItemsSummary(order);
  const count = orderItemCount(order);
  const thumbs = items.slice(0, 3).map((item) => `
    <img src="${item.imagen}" alt="${escapeHtml(item.nombre)}" onerror="this.src='imagenes/FILTRO DE ACEITE.jpg'">
  `).join("");
  const extra = items.length > 3 ? `<span class="order-thumb-more">+${items.length - 3}</span>` : "";
  const progress = state === "CANCELADO" ? 0 : meta.progress;
  const cancelledDate = state === "CANCELADO" && Array.isArray(order.historial) && order.historial.length
    ? order.historial[order.historial.length - 1].fechaCambio
    : null;

  return `
    <article class="order-card" data-order-card="${order.id}">
      <div class="order-card-head">
        <div class="d-flex align-items-start gap-3">
          <div class="order-icon tone-${meta.tone}">${meta.icon}</div>
          <div>
            <div class="d-flex align-items-center flex-wrap gap-2">
              <h3 class="h6 mb-0">Pedido #${order.id}</h3>
              <span class="order-status tone-${meta.tone}">${meta.label}</span>
            </div>
            <p class="small text-muted mb-1">${formatShortDate(order.fechaCreacion)} · ${count} artículo(s) · ${order.tipoEntrega === "provincia" ? "Provincia" : "Lima local"}</p>
            <span class="small text-muted">Código: ${escapeHtml(order.codigoSeguimiento || "—")}</span>
          </div>
        </div>
        <div class="text-end order-card-price">
          <strong>${formatSoles(order.total)}</strong>
          <span class="d-block small text-muted">${state === "ENTREGADO" ? "Completado" : state === "CANCELADO" ? "Reembolso simulado" : "Pago simulado"}</span>
        </div>
      </div>
      ${state === "CANCELADO" ? "" : `<div class="order-progress"><div class="tone-${meta.tone}" style="width:${progress}%"></div></div>`}
      <div class="order-card-body">
        <div class="order-thumbs">${thumbs}${extra}</div>
        <div class="order-card-info">
          <span>${state === "ENTREGADO" ? "Entregado el" : state === "CANCELADO" ? "Cancelado el" : "Entrega estimada"}</span>
          <strong>${formatDateTime(state === "CANCELADO" && cancelledDate ? cancelledDate : order.fechaEntregaEstimada)}</strong>
          <small>${escapeHtml(order.direccion || "Dirección por coordinar")}</small>
        </div>
      </div>
      <div class="order-card-actions">
        <button type="button" class="btn btn-emark btn-sm" data-track="${order.id}">
          ${state === "EN_CAMINO" ? "Seguir pedido" : "Ver seguimiento"}
        </button>
        ${canClientCancel(order) ? `<button type="button" class="btn btn-outline-danger btn-sm" data-cancel="${order.id}">Cancelar pedido</button>` : ""}
      </div>
    </article>
  `;
}

function bindTrackingActions(order) {
  const container = document.getElementById("tracking-content");
  if (!container) return;

  container.querySelectorAll("[data-refresh-order]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      btn.disabled = true;
      btn.textContent = "Actualizando...";
      try {
        const updated = await fetchOrderFromAPI(order.id);
        currentTrackingOrder = updated;
        cuentaOrders = cuentaOrders.map((o) => (o.id === updated.id ? updated : o));
        renderAccountStats();
        renderAccountOrders();
        container.innerHTML = renderTrackingContent(updated);
        bindTrackingActions(updated);
        showToast("Seguimiento actualizado");
      } catch (err) {
        showToast(err.message);
      } finally {
        btn.disabled = false;
        btn.textContent = "↻ Actualizar seguimiento";
      }
    });
  });

  container.querySelectorAll("[data-cancel-order]").forEach((btn) => {
    btn.addEventListener("click", () => {
      requestCancelOrder(order, async () => {
        await reloadAccountOrders();
        const updated = cuentaOrders.find((o) => o.id === order.id);
        if (updated) openTrackingModal(updated.id);
      });
    });
  });
}

function openTrackingModal(orderId) {
  const order = cuentaOrders.find((o) => o.id === Number(orderId));
  if (!order) {
    showToast("No encontramos ese pedido");
    return;
  }
  currentTrackingOrder = order;
  const title = document.getElementById("tracking-order-title");
  if (title) title.textContent = `Seguimiento del pedido #${order.id}`;
  const subtitle = document.getElementById("tracking-order-subtitle");
  if (subtitle) subtitle.textContent = `${order.nombreCliente || "Cliente"} · ${formatSoles(order.total)}`;
  const content = document.getElementById("tracking-content");
  if (content) {
    content.innerHTML = renderTrackingContent(order);
    bindTrackingActions(order);
  }
  const modalEl = document.getElementById("trackingModal");
  if (modalEl) bootstrap.Modal.getOrCreateInstance(modalEl).show();
}

function renderAccountOrders() {
  const container = document.getElementById("account-orders");
  if (!container) return;

  if (!cuentaOrders.length) {
    container.innerHTML = `
      <div class="account-empty">
        <div class="account-empty-icon">📦</div>
        <h3 class="h5">Todavía no tienes pedidos</h3>
        <p class="text-muted">Cuando compres un repuesto podrás seguir su entrega paso a paso desde aquí.</p>
        <a href="catalogo.html" class="btn btn-emark">Explorar catálogo</a>
      </div>
    `;
    return;
  }

  const q = accountSearch.toLowerCase().trim();
  const filtered = cuentaOrders.filter((order) => {
    const state = normalizeOrderState(order.estado);
    const matchesFilter =
      accountFilter === "TODOS" ||
      (accountFilter === "EN_CURSO" && !["ENTREGADO", "CANCELADO"].includes(state)) ||
      state === accountFilter;
    const matchesSearch = !q ||
      String(order.id).includes(q) ||
      (order.codigoSeguimiento || "").toLowerCase().includes(q) ||
      (order.nombreCliente || "").toLowerCase().includes(q);
    return matchesFilter && matchesSearch;
  });

  if (!filtered.length) {
    container.innerHTML = `<div class="account-empty"><p class="text-muted mb-0">No hay pedidos que coincidan con el filtro.</p></div>`;
    return;
  }

  container.innerHTML = filtered.map(renderOrderCard).join("");

  container.querySelectorAll("[data-track]").forEach((btn) => {
    btn.addEventListener("click", () => openTrackingModal(btn.getAttribute("data-track")));
  });
  container.querySelectorAll("[data-cancel]").forEach((btn) => {
    const order = cuentaOrders.find((o) => o.id === Number(btn.getAttribute("data-cancel")));
    if (!order) return;
    btn.addEventListener("click", () => {
      requestCancelOrder(order, async () => {
        await reloadAccountOrders();
        const updated = cuentaOrders.find((o) => o.id === order.id);
        if (updated) openTrackingModal(updated.id);
      });
    });
  });
}

async function reloadAccountOrders() {
  try {
    cuentaOrders = await fetchMyOrders();
    renderAccountStats();
    renderAccountOrders();
    return cuentaOrders;
  } catch (err) {
    showToast(err.message);
    return cuentaOrders;
  }
}

async function initCuentaPage() {
  const user = getCurrentUser();
  const gate = document.getElementById("account-login-gate");
  const content = document.getElementById("account-content");

  if (!user) {
    gate?.classList.remove("d-none");
    content?.classList.add("d-none");
    document.getElementById("btn-account-login")?.addEventListener("click", () => {
      new bootstrap.Modal(document.getElementById("authModal")).show();
    });
    return;
  }

  gate?.classList.add("d-none");
  content?.classList.remove("d-none");
  renderAccountProfile(user);
  renderAccountStats();

  try {
    const [, orders] = await Promise.all([fetchProductsFromAPI(), fetchMyOrders()]);
    cuentaOrders = orders || [];
  } catch (err) {
    showToast(err.message);
    cuentaOrders = [];
  }

  renderAccountStats();
  renderAccountOrders();

  document.querySelectorAll("[data-order-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      accountFilter = btn.getAttribute("data-order-filter");
      renderAccountStats();
      renderAccountOrders();
    });
  });

  document.getElementById("account-order-search")?.addEventListener("input", (e) => {
    accountSearch = e.target.value;
    renderAccountOrders();
  });

  document.getElementById("btn-account-refresh")?.addEventListener("click", async () => {
    await reloadAccountOrders();
    showToast("Pedidos actualizados");
  });

  const params = new URLSearchParams(window.location.search);
  const openId = Number(params.get("pedido"));
  if (openId) {
    setTimeout(() => openTrackingModal(openId), 450);
  }
}

// ==========================================
// 7. VISTA: PANEL ADMINISTRADOR (CRUD)
// ==========================================
async function initAdminPage() {
  const user = getCurrentUser();
  if (!user || user.rol !== "ROLE_ADMINISTRADOR") {
    alert("Acceso Restringido: Se requieren permisos de Administrador.");
    window.location.href = "index.html";
    return;
  }

  const infoEl = document.getElementById("admin-user-info");
  if (infoEl) infoEl.textContent = `Sesión: ${user.nombre} (${user.correo})`;

  initAdminOrdersPanel();

  const tbody = document.getElementById("admin-product-tbody");
  const countEl = document.getElementById("admin-product-count");
  const searchInput = document.getElementById("admin-search");
  const formProd = document.getElementById("form-producto");
  const modalProdEl = document.getElementById("productoModal");
  const modalProd = new bootstrap.Modal(modalProdEl);

  async function loadAdminProducts() {
    const list = await fetchProductsFromAPI();
    renderTable(list);
  }

  function renderTable(list) {
    if (countEl) countEl.textContent = list.length;
    if (!tbody) return;

    if (!list.length) {
      tbody.innerHTML = `<tr><td colspan="8" class="text-center py-4 text-muted">No hay repuestos registrados.</td></tr>`;
      return;
    }

    tbody.innerHTML = list
      .map(
        (p) => `
      <tr>
        <td class="fw-bold">${p.id}</td>
        <td>
          <img src="${p.imagen}" alt="${p.nombre}" class="rounded" style="width: 48px; height: 48px; object-fit: cover;" onerror="this.src='imagenes/FILTRO DE ACEITE.jpg'">
        </td>
        <td>
          <strong>${p.nombre}</strong><br>
          <small class="text-muted">${p.categoria}</small>
        </td>
        <td>${p.marca}</td>
        <td>${p.maquinaria}</td>
        <td class="fw-bold text-dark">${formatSoles(p.precio)}</td>
        <td><span class="badge ${p.stock > 5 ? "bg-success" : "bg-warning text-dark"}">${p.stock} un.</span></td>
        <td class="text-center">
          <button class="btn btn-sm btn-outline-primary me-1" data-edit="${p.id}">Editar</button>
          <button class="btn btn-sm btn-outline-danger" data-delete="${p.id}">Eliminar</button>
        </td>
      </tr>
    `
      )
      .join("");

    tbody.querySelectorAll("[data-edit]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = Number(btn.getAttribute("data-edit"));
        const prod = productos.find((x) => x.id === id);
        if (prod) openEditProduct(prod);
      });
    });

    tbody.querySelectorAll("[data-delete]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = Number(btn.getAttribute("data-delete"));
        deleteProduct(id);
      });
    });
  }

  function openEditProduct(p) {
    document.getElementById("productoModalTitle").textContent = "Modificar Repuesto";
    document.getElementById("prod-id").value = p.id;
    document.getElementById("prod-nombre").value = p.nombre;
    document.getElementById("prod-categoria").value = p.categoriaId || 1;
    document.getElementById("prod-precio").value = p.precio;
    document.getElementById("prod-stock").value = p.stock;
    document.getElementById("prod-marca").value = p.marca;
    document.getElementById("prod-maquinaria").value = p.maquinaria;
    document.getElementById("prod-imagen").value = p.imagen;
    document.getElementById("prod-desc").value = p.descripcion;
    document.getElementById("prod-specs").value = (p.specs || []).join(", ");
    modalProd.show();
  }

  document.getElementById("btn-nuevo-producto")?.addEventListener("click", () => {
    document.getElementById("productoModalTitle").textContent = "Nuevo Repuesto";
    formProd.reset();
    document.getElementById("prod-id").value = "";
  });

  formProd.addEventListener("submit", async (e) => {
    e.preventDefault();
    const id = document.getElementById("prod-id").value;
    const body = {
      nombre: document.getElementById("prod-nombre").value.trim(),
      categoriaId: Number(document.getElementById("prod-categoria").value),
      precio: Number(document.getElementById("prod-precio").value),
      stock: Number(document.getElementById("prod-stock").value),
      marca: document.getElementById("prod-marca").value.trim(),
      maquinaria: document.getElementById("prod-maquinaria").value.trim(),
      urlImagen: document.getElementById("prod-imagen").value.trim() || "imagenes/FILTRO DE ACEITE.jpg",
      descripcion: document.getElementById("prod-desc").value.trim(),
      especificaciones: document.getElementById("prod-specs").value.trim(),
    };

    const token = getAuthToken();
    const isEdit = Boolean(id);
    const url = isEdit ? `${EMARK.API_BASE_URL}/productos/${id}` : `${EMARK.API_BASE_URL}/productos`;
    const method = isEdit ? "PUT" : "POST";

    try {
      const res = await fetch(url, {
        method,
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${token}`,
        },
        body: JSON.stringify(body),
      });

      if (!res.ok) throw new Error("Error al guardar el producto en el servidor");

      modalProd.hide();
      showToast(isEdit ? "Producto actualizado con éxito" : "Nuevo producto registrado");
      loadAdminProducts();
    } catch (err) {
      showToast(err.message);
    }
  });

  async function deleteProduct(id) {
    if (!confirm(`¿Estás seguro de eliminar el producto #${id}?`)) return;
    const token = getAuthToken();
    try {
      const res = await fetch(`${EMARK.API_BASE_URL}/productos/${id}`, {
        method: "DELETE",
        headers: {
          "Authorization": `Bearer ${token}`,
        },
      });
      if (!res.ok) throw new Error("Error al eliminar el producto");
      showToast("Producto eliminado del catálogo");
      loadAdminProducts();
    } catch (err) {
      showToast(err.message);
    }
  }

  searchInput?.addEventListener("input", () => {
    const q = searchInput.value.toLowerCase().trim();
    const filtered = productos.filter(
      (p) =>
        p.nombre.toLowerCase().includes(q) ||
        p.marca.toLowerCase().includes(q) ||
        p.maquinaria.toLowerCase().includes(q)
    );
    renderTable(filtered);
  });

  loadAdminProducts();
}

// ==========================================
// 7.1. ADMINISTRACIÓN DE PEDIDOS Y ENTREGAS
// ==========================================
let adminOrders = [];
let adminOrdersFilter = "TODOS";
let adminOrdersSearch = "";
let adminSelectedOrder = null;

async function initAdminOrdersPanel() {
  const tbody = document.getElementById("admin-orders-tbody");
  if (!tbody) return;

  const modalEl = document.getElementById("adminOrderModal");
  const modal = modalEl ? new bootstrap.Modal(modalEl) : null;
  const stateSelect = document.getElementById("admin-order-state");
  const commentInput = document.getElementById("admin-order-comment");
  const saveBtn = document.getElementById("btn-admin-save-order");
  const cancelBtn = document.getElementById("btn-admin-cancel-order");
  const filterSelect = document.getElementById("admin-order-filter");
  const searchInput = document.getElementById("admin-order-search");
  const refreshBtn = document.getElementById("btn-admin-refresh-orders");

  stateSelect.innerHTML = ORDER_FLOW
    .map((key) => `<option value="${key}">${ORDER_STATUS[key].icon} ${ORDER_STATUS[key].label}</option>`)
    .join("");

  function setText(id, value) {
    const el = document.getElementById(id);
    if (el) el.textContent = value;
  }

  function renderAdminOrderStats() {
    const active = adminOrders.filter((o) => !["ENTREGADO", "CANCELADO"].includes(normalizeOrderState(o.estado))).length;
    const delivered = adminOrders.filter((o) => normalizeOrderState(o.estado) === "ENTREGADO").length;
    const cancelled = adminOrders.filter((o) => normalizeOrderState(o.estado) === "CANCELADO").length;
    const sales = adminOrders
      .filter((o) => normalizeOrderState(o.estado) !== "CANCELADO")
      .reduce((sum, o) => sum + Number(o.total || 0), 0);

    setText("admin-stat-orders", adminOrders.length);
    setText("admin-stat-active", active);
    setText("admin-stat-delivered", delivered);
    setText("admin-stat-cancelled", cancelled);
    setText("admin-stat-sales", formatSoles(sales));
    setText("admin-order-count", adminOrders.length);
    setText("admin-order-badge", active);
  }

  function renderAdminOrdersTable() {
    const q = adminOrdersSearch.toLowerCase().trim();
    const filtered = adminOrders.filter((order) => {
      const state = normalizeOrderState(order.estado);
      const matchesFilter =
        adminOrdersFilter === "TODOS" ||
        (adminOrdersFilter === "EN_CURSO" && !["ENTREGADO", "CANCELADO"].includes(state)) ||
        state === adminOrdersFilter;
      const matchesSearch = !q ||
        String(order.id).includes(q) ||
        (order.codigoSeguimiento || "").toLowerCase().includes(q) ||
        (order.nombreCliente || "").toLowerCase().includes(q) ||
        (order.documentoCliente || "").toLowerCase().includes(q);
      return matchesFilter && matchesSearch;
    });

    if (!filtered.length) {
      tbody.innerHTML = `<tr><td colspan="6" class="text-center py-4 text-muted">No hay pedidos que coincidan con los filtros.</td></tr>`;
      return;
    }

    tbody.innerHTML = filtered.map((order) => {
      const state = normalizeOrderState(order.estado);
      const meta = orderStatus(state);
      return `
        <tr>
          <td>
            <strong>#${order.id}</strong><br>
            <small class="text-muted">${escapeHtml(order.codigoSeguimiento || "—")}</small>
          </td>
          <td>
            <strong class="small">${escapeHtml(order.nombreCliente || "—")}</strong><br>
            <small class="text-muted">${escapeHtml(order.documentoCliente || "—")}</small>
          </td>
          <td class="small">
            ${order.tipoEntrega === "provincia" ? "Provincia" : "Lima local"}<br>
            <small class="text-muted">${escapeHtml(order.transportista || "—")}</small>
          </td>
          <td class="fw-bold">${formatSoles(order.total)}</td>
          <td style="min-width: 150px;">
            <span class="order-status tone-${meta.tone}">${meta.icon} ${meta.short}</span>
            <div class="admin-mini-progress mt-2"><div class="tone-${meta.tone}" style="width:${state === "CANCELADO" ? 0 : meta.progress}%"></div></div>
          </td>
          <td class="text-end text-nowrap">
            <button type="button" class="btn btn-sm btn-outline-primary" data-admin-order="${order.id}">Gestionar</button>
            ${canAdminCancel(order) ? `<button type="button" class="btn btn-sm btn-outline-danger ms-1" data-admin-cancel="${order.id}">Cancelar</button>` : ""}
          </td>
        </tr>
      `;
    }).join("");

    tbody.querySelectorAll("[data-admin-order]").forEach((btn) => {
      btn.addEventListener("click", () => openAdminOrder(Number(btn.getAttribute("data-admin-order"))));
    });
    tbody.querySelectorAll("[data-admin-cancel]").forEach((btn) => {
      const order = adminOrders.find((o) => o.id === Number(btn.getAttribute("data-admin-cancel")));
      if (!order) return;
      btn.addEventListener("click", () => {
        requestCancelOrder(order, async () => {
          await loadAdminOrders();
        });
      });
    });
  }

  function renderAdminOrderDetail(order) {
    const detail = document.getElementById("admin-order-detail");
    if (!detail) return;
    detail.innerHTML = renderTrackingContent(order, { admin: true });
    const title = document.getElementById("admin-order-title");
    if (title) title.textContent = `Pedido #${order.id}`;
    const subtitle = document.getElementById("admin-order-subtitle");
    if (subtitle) subtitle.textContent = `${order.nombreCliente || "Cliente"} · ${order.codigoSeguimiento || "Sin código"}`;
    if (stateSelect) stateSelect.value = normalizeOrderState(order.estado);
    if (commentInput) commentInput.value = "";
    if (saveBtn) {
      saveBtn.disabled = normalizeOrderState(order.estado) === "CANCELADO";
      saveBtn.textContent = "Actualizar estado";
    }
    if (cancelBtn) cancelBtn.disabled = !canAdminCancel(order);
  }

  function openAdminOrder(id) {
    const order = adminOrders.find((o) => o.id === Number(id));
    if (!order) return;
    adminSelectedOrder = order;
    renderAdminOrderDetail(order);
    if (modal) modal.show();
  }

  async function loadAdminOrders() {
    try {
      adminOrders = await fetchAllOrdersFromAPI();
      renderAdminOrderStats();
      renderAdminOrdersTable();
      const badge = document.getElementById("admin-order-badge");
      if (badge) badge.textContent = adminOrders.filter((o) => !["ENTREGADO", "CANCELADO"].includes(normalizeOrderState(o.estado))).length;
    } catch (err) {
      tbody.innerHTML = `<tr><td colspan="6" class="text-center py-4 text-danger">${escapeHtml(err.message)}</td></tr>`;
      showToast(err.message);
    }
  }

  filterSelect?.addEventListener("change", () => {
    adminOrdersFilter = filterSelect.value;
    renderAdminOrdersTable();
  });
  searchInput?.addEventListener("input", () => {
    adminOrdersSearch = searchInput.value;
    renderAdminOrdersTable();
  });
  refreshBtn?.addEventListener("click", async () => {
    await loadAdminOrders();
    showToast("Pedidos actualizados");
  });

  saveBtn?.addEventListener("click", async () => {
    if (!adminSelectedOrder) return;
    const nuevoEstado = stateSelect.value;
    if (nuevoEstado === normalizeOrderState(adminSelectedOrder.estado)) {
      showToast("Selecciona un estado diferente al actual");
      return;
    }
    try {
      saveBtn.disabled = true;
      saveBtn.textContent = "Guardando...";
      const updated = await updateOrderStateInAPI(adminSelectedOrder.id, nuevoEstado, commentInput?.value.trim());
      adminOrders = adminOrders.map((o) => (o.id === updated.id ? updated : o));
      adminSelectedOrder = updated;
      renderAdminOrderStats();
      renderAdminOrdersTable();
      renderAdminOrderDetail(updated);
      showToast(`Pedido #${updated.id} actualizado a "${orderStatus(updated.estado).label}"`);
    } catch (err) {
      showToast(err.message);
    } finally {
      if (saveBtn) {
        saveBtn.disabled = false;
        saveBtn.textContent = "Actualizar estado";
      }
    }
  });

  cancelBtn?.addEventListener("click", () => {
    if (!adminSelectedOrder) return;
    const order = adminSelectedOrder;
    requestCancelOrder(order, async () => {
      await loadAdminOrders();
      openAdminOrder(order.id);
    });
  });

  document.querySelector('[data-bs-target="#tab-pedidos"]')?.addEventListener("shown.bs.tab", () => {
    loadAdminOrders();
  });

  if (!productos.length) {
    await fetchProductsFromAPI();
  }
  await loadAdminOrders();
}
function initHeaderSearch() {
  document.querySelectorAll("[data-header-search]").forEach((f) => {
    f.addEventListener("submit", (e) => {
      e.preventDefault();
      const input = f.querySelector('input[type="search"]');
      const q = (input?.value || "").trim();
      if (q) window.location.href = `catalogo.html?q=${encodeURIComponent(q)}`;
    });
  });
}

// ==========================================
// 8. INICIALIZACIÓN GENERAL
// ==========================================
document.addEventListener("DOMContentLoaded", () => {
  ensureAuthModalInDOM();
  verificarSesionLocal();
  renderAuthNav();
  updateCartBadge();
  initHeaderSearch();

  const page = document.body.dataset.page;
  if (page === "home") initHomeFeatured();
  if (page === "catalog") initCatalogPage();
  if (page === "cart") initCartPage();
  if (page === "account") initCuentaPage();
  if (page === "admin") initAdminPage();
});
