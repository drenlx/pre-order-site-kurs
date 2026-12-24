(function () {
  var F = (window.FORMA = window.FORMA || {});
  var TOKEN_KEY = "forma_token_v1";
  var USER_KEY = "forma_user_v1";
  var FALLBACK_PRODUCTS = (F.PRODUCTS || []).slice();
  var CATEGORY_SLUGS = {
    "верх": "top",
    "низ": "bottom",
    "аксессуары": "accessory"
  };

  function apiBase() {
    if (window.location.protocol === "file:") return "http://localhost:8080";
    var port = window.location.port;
    if (port === "5500" || port === "5173" || port === "3000") return "http://localhost:8080";
    return "";
  }

  var BASE = apiBase();

  function parseResponse(response) {
    return response.text().then(function (text) {
      var data = null;
      if (text) {
        try {
          data = JSON.parse(text);
        } catch (error) {
          data = null;
        }
      }
      if (!response.ok) {
        var message = (data && data.message) || "Ошибка запроса (" + response.status + ")";
        var apiError = new Error(message);
        apiError.status = response.status;
        apiError.details = data && data.details;
        throw apiError;
      }
      return data;
    });
  }

  function request(path, options) {
    var config = options || {};
    var headers = Object.assign({ Accept: "application/json" }, config.headers || {});
    if (config.body && !headers["Content-Type"]) {
      headers["Content-Type"] = "application/json";
    }
    var token = F.getToken();
    if (token) {
      headers.Authorization = "Bearer " + token;
    }

    return fetch(BASE + path, {
      method: config.method || "GET",
      headers: headers,
      body: config.body ? JSON.stringify(config.body) : undefined
    }).then(parseResponse).catch(function (error) {
      if (error instanceof TypeError) {
        var offline = new Error("Сервер недоступен. Запустите backend: ./Запуск.command или java -jar target/preorder-v3-1.0.0.jar");
        offline.status = 0;
        throw offline;
      }
      throw error;
    });
  }

  function query(params) {
    var search = new URLSearchParams();
    Object.keys(params || {}).forEach(function (key) {
      var value = params[key];
      if (value !== undefined && value !== null && value !== "") {
        search.set(key, value);
      }
    });
    var text = search.toString();
    return text ? "?" + text : "";
  }

  F.API_BASE = BASE;

  F.getToken = function () {
    try {
      return localStorage.getItem(TOKEN_KEY);
    } catch (error) {
      return null;
    }
  };

  F.getUser = function () {
    try {
      return JSON.parse(localStorage.getItem(USER_KEY) || "null");
    } catch (error) {
      return null;
    }
  };

  F.saveSession = function (auth) {
    if (!auth) return;
    localStorage.setItem(TOKEN_KEY, auth.token);
    localStorage.setItem(USER_KEY, JSON.stringify(auth.user));
  };

  F.updateUser = function (user) {
    if (user) {
      localStorage.setItem(USER_KEY, JSON.stringify(user));
    }
  };

  F.clearSession = function () {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
  };

  F.isAuthenticated = function () {
    return Boolean(F.getToken());
  };

  F.isAdmin = function () {
    var user = F.getUser();
    return Boolean(user && user.role === "ADMIN");
  };

  F.api = {
    register: function (payload) {
      return request("/api/auth/register", { method: "POST", body: payload });
    },
    login: function (payload) {
      return request("/api/auth/login", { method: "POST", body: payload });
    },
    me: function () {
      return request("/api/auth/me").then(function (user) {
        F.updateUser(user);
        return user;
      });
    },
    getProducts: function (params) {
      return request("/api/products" + query(params));
    },
    getProduct: function (id) {
      return request("/api/products/" + encodeURIComponent(id));
    },
    getCategories: function () {
      return request("/api/categories");
    },
    myPreorders: function () {
      return request("/api/preorders/my");
    },
    createPreorder: function (payload) {
      return request("/api/preorders", { method: "POST", body: payload });
    },
    createPreorderBatch: function (payload) {
      return request("/api/preorders/batch", { method: "POST", body: payload });
    },
    cancelPreorder: function (id) {
      return request("/api/preorders/" + encodeURIComponent(id) + "/cancel", { method: "PATCH" });
    },
    adminPreorders: function (status) {
      return request("/api/admin/preorders" + query({ status: status }));
    },
    updatePreorderStatus: function (id, status) {
      return request("/api/admin/preorders/" + encodeURIComponent(id) + "/status", {
        method: "PATCH",
        body: { status: status }
      });
    },
    adminProducts: function () {
      return request("/api/admin/products");
    },
    adminUsers: function () {
      return request("/api/admin/users");
    },
    createProduct: function (payload) {
      return request("/api/admin/products", { method: "POST", body: payload });
    },
    updateProduct: function (id, payload) {
      return request("/api/admin/products/" + encodeURIComponent(id), { method: "PUT", body: payload });
    },
    replenishSize: function (id, sizeLabel, amount) {
      return request("/api/admin/products/" + encodeURIComponent(id) + "/sizes/replenish", {
        method: "POST",
        body: { sizeLabel: sizeLabel, amount: Number(amount) }
      });
    },
    deleteProduct: function (id) {
      return request("/api/admin/products/" + encodeURIComponent(id), { method: "DELETE" });
    },
    uploadImage: function (filename, dataUrl) {
      return request("/api/admin/uploads", {
        method: "POST",
        body: { filename: filename, dataUrl: dataUrl }
      });
    },
    validatePromoCode: function (code, orderAmount) {
      return request("/api/promocodes/validate", {
        method: "POST",
        body: { code: code, orderAmount: Number(orderAmount) }
      });
    },
    adminPromoCodes: function () {
      return request("/api/admin/promocodes");
    },
    createPromoCode: function (payload) {
      return request("/api/admin/promocodes", { method: "POST", body: payload });
    },
    togglePromoCode: function (id) {
      return request("/api/admin/promocodes/" + encodeURIComponent(id) + "/toggle", { method: "PATCH" });
    },
    deletePromoCode: function (id) {
      return request("/api/admin/promocodes/" + encodeURIComponent(id), { method: "DELETE" });
    },
    report: function (from, to) {
      return request("/api/admin/reports/summary" + query({ from: from, to: to }));
    }
  };

  function findFallback(name) {
    return FALLBACK_PRODUCTS.find(function (product) {
      return product.name === name;
    });
  }

  function getAvailable(product) {
    if (product.availableQuantity !== undefined && product.availableQuantity !== null) {
      return Math.max(0, Number(product.availableQuantity));
    }
    return Math.max(0, Number(product.stockLimit || 0));
  }

  function isPreorderPossible(product) {
    if (product.status !== "ACTIVE") return false;
    if (getAvailable(product) <= 0) return false;
    var today = new Date().toISOString().slice(0, 10);
    if (product.preorderStartDate && today < product.preorderStartDate) return false;
    if (product.preorderEndDate && today > product.preorderEndDate) return false;
    return true;
  }

  function statusBadge(product, fallback) {
    if (product.status === "SOLD_OUT") return "Распродан";
    if (product.status === "COMING_SOON") return "Скоро в продаже";
    if (product.status === "INACTIVE") return "Неактивен";
    if (getAvailable(product) <= 0) return "Распродан";
    return fallback && fallback.badge ? fallback.badge : "";
  }

  function mapProduct(product) {
    var fallback = findFallback(product.name) || {};
    var category = CATEGORY_SLUGS[String(product.categoryName || "").toLowerCase()] || fallback.category || "top";
    var available = getAvailable(product);
    var reserved = Number(product.reservedQuantity || 0);
    var sold = Number(product.soldQuantity || 0);
    var possible = isPreorderPossible(product);

    var sizes = [];
    if (Array.isArray(product.sizes) && product.sizes.length) {
      sizes = product.sizes.map(function (s) {
        var avail = Number(s.availableQuantity != null ? s.availableQuantity : s.stockLimit || 0);
        return {
          id: s.id,
          label: s.label,
          stockLimit: Number(s.stockLimit || 0),
          reservedQuantity: Number(s.reservedQuantity || 0),
          soldQuantity: Number(s.soldQuantity || 0),
          availableQuantity: avail,
          stock: possible ? avail : 0
        };
      });
    } else {
      var labels = String(product.size || "ONE SIZE")
        .split(",")
        .map(function (value) { return value.trim(); })
        .filter(Boolean);
      sizes = labels.map(function (label) {
        return {
          label: label,
          stockLimit: Number(product.stockLimit || 0),
          reservedQuantity: reserved,
          soldQuantity: sold,
          availableQuantity: available,
          stock: possible ? available : 0
        };
      });
    }

    return {
      id: product.id,
      name: product.name,
      category: category,
      categoryId: product.categoryId,
      categoryName: product.categoryName,
      color: product.color || fallback.color || "",
      price: Number(product.price),
      stockLimit: Number(product.stockLimit || 0),
      reservedQuantity: reserved,
      soldQuantity: sold,
      availableQuantity: available,
      status: product.status,
      statusLabel: product.statusLabel,
      preorderStartDate: product.preorderStartDate,
      preorderEndDate: product.preorderEndDate,
      arrivalDate: product.arrivalDate,
      image: product.imageUrl || fallback.image || "assets/favicon.svg",
      badge: statusBadge(product, fallback),
      sizes: sizes,
      description: product.description || fallback.description || "",
      composition: fallback.composition || "",
      care: fallback.care || ""
    };
  }

  F.ensureCatalog = function (force) {
    if (F._catalogPromise && !force) {
      return F._catalogPromise;
    }

    F._catalogPromise = Promise.all([F.api.getProducts(), F.api.getCategories()])
      .then(function (results) {
        var products = results[0];
        var categories = results[1];
        F.CATEGORIES = categories;
        F.PRODUCTS = products.map(mapProduct);
        F.API_AVAILABLE = true;
        return F.PRODUCTS;
      })
      .catch(function (error) {
        console.warn("Каталог загружен из локального резерва:", error.message);
        F.API_AVAILABLE = false;
        F.PRODUCTS = FALLBACK_PRODUCTS.slice();
        F.CATEGORIES = Object.keys(F.CATEGORY_LABELS || {}).map(function (slug, index) {
          return { id: index + 1, name: F.CATEGORY_LABELS[slug], description: "" };
        });
        return F.PRODUCTS;
      });

    return F._catalogPromise;
  };

  F.findProduct = function (id) {
    return (F.PRODUCTS || []).find(function (product) {
      return String(product.id) === String(id);
    });
  };
})();
