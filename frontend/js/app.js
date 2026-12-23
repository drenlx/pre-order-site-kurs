(function () {
  var F = window.FORMA;
  var CART_KEY = "forma_cart_v2";

  F.formatPrice = function (value) {
    return new Intl.NumberFormat("ru-RU").format(Math.round(value)) + " ₽";
  };

  F.escapeHTML = function (value) {
    return String(value == null ? "" : value)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  };

  F.STATUS_LABELS = {
    NEW: "Новый",
    CONFIRMED: "Подтверждён",
    READY: "Готов к выдаче",
    COMPLETED: "Завершён",
    CANCELLED: "Отменён",
    ACTIVE: "Активен",
    INACTIVE: "Неактивен",
    SOLD_OUT: "Распродан",
    COMING_SOON: "Скоро в продаже"
  };

  F.statusLabel = function (status) {
    return F.STATUS_LABELS[status] || status || "";
  };

  F.statusClass = function (status) {
    return "status status--" + String(status || "").toLowerCase();
  };

  F.formatDate = function (value) {
    if (!value) return "";
    var date = new Date(value.length <= 10 ? value + "T00:00:00" : value);
    if (isNaN(date.getTime())) return value;
    return new Intl.DateTimeFormat("ru-RU", {
      day: "2-digit",
      month: "2-digit",
      year: "numeric"
    }).format(date);
  };

  F.formatDateTime = function (value) {
    if (!value) return "";
    var date = new Date(value);
    if (isNaN(date.getTime())) return value;
    return new Intl.DateTimeFormat("ru-RU", {
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit"
    }).format(date);
  };

  F.getProduct = function (id) {
    return F.findProduct
      ? F.findProduct(id)
      : (F.PRODUCTS || []).find(function (product) {
          return String(product.id) === String(id);
        });
  };

  F.getCart = function () {
    try {
      var raw = JSON.parse(localStorage.getItem(CART_KEY) || "[]");
      if (!Array.isArray(raw)) return [];
      return raw
        .map(function (item) {
          var product = F.getProduct(item.id);
          if (!product) return null;
          var size = product.sizes.find(function (option) {
            return option.label === item.size;
          });
          if (!size || size.stock <= 0) return null;
          var qty = Math.min(Math.max(1, Number(item.qty) || 1), size.stock);
          return { id: product.id, size: size.label, qty: qty };
        })
        .filter(Boolean);
    } catch (error) {
      return [];
    }
  };

  F.saveCart = function (cart) {
    localStorage.setItem(CART_KEY, JSON.stringify(cart));
    F.updateCartCount();
    window.dispatchEvent(new CustomEvent("forma:cartchange"));
  };

  F.cartCount = function () {
    return F.getCart().reduce(function (sum, item) {
      return sum + item.qty;
    }, 0);
  };

  F.updateCartCount = function () {
    var count = F.cartCount();
    document.querySelectorAll("[data-cart-count]").forEach(function (node) {
      node.textContent = String(count);
    });
  };

  F.addToCart = function (productId, sizeLabel, qty) {
    var product = F.getProduct(productId);
    if (!product) return { ok: false, message: "Товар не найден" };

    var size = product.sizes.find(function (option) {
      return option.label === sizeLabel;
    });
    if (!size || size.stock <= 0) {
      return { ok: false, message: "Этого размера нет в наличии" };
    }

    var amount = Math.max(1, Number(qty) || 1);
    var cart = F.getCart();
    var existing = cart.find(function (item) {
      return String(item.id) === String(productId) && item.size === sizeLabel;
    });
    var nextQty = (existing ? existing.qty : 0) + amount;

    if (nextQty > size.stock) {
      return { ok: false, message: "Для размера " + sizeLabel + " доступно " + size.stock + " шт." };
    }

    if (existing) {
      existing.qty = nextQty;
    } else {
      cart.push({ id: product.id, size: sizeLabel, qty: amount });
    }

    F.saveCart(cart);
    return { ok: true, message: "Добавлено в корзину" };
  };

  F.plural = function (number, forms) {
    var n = Math.abs(number) % 100;
    var n1 = n % 10;
    if (n > 10 && n < 20) return forms[2];
    if (n1 > 1 && n1 < 5) return forms[1];
    if (n1 === 1) return forms[0];
    return forms[2];
  };

  F.toast = function (message) {
    var toast = document.getElementById("forma-toast");
    if (!toast) {
      toast = document.createElement("div");
      toast.id = "forma-toast";
      toast.className = "toast";
      toast.setAttribute("role", "status");
      toast.setAttribute("aria-live", "polite");
      document.body.appendChild(toast);
    }

    toast.textContent = message;
    toast.classList.add("is-visible");
    clearTimeout(toast._timer);
    toast._timer = setTimeout(function () {
      toast.classList.remove("is-visible");
    }, 2400);
  };

  F.CATEGORY_PAGES = {
    top: "category-top.html",
    bottom: "category-bottom.html",
    accessory: "category-accessories.html"
  };

  F.productCardHTML = function (product) {
    var hasStock = product.sizes.some(function (size) {
      return size.stock > 0;
    });

    var sizes = product.sizes
      .map(function (size) {
        return (
          '<button type="button" class="quick-size" data-quick-size="' +
          F.escapeHTML(size.label) +
          '"' +
          (size.stock <= 0 ? " disabled" : "") +
          ">" +
          F.escapeHTML(size.label) +
          '<span class="quick-size__cnt">' + size.stock + "</span>" +
          "</button>"
        );
      })
      .join("");

    var sizePills = product.sizes
      .map(function (size) {
        return (
          '<span class="size-pill' + (size.stock <= 0 ? " is-out" : "") + '" title="Размер ' +
          F.escapeHTML(size.label) + ': осталось ' + size.stock + ' шт.">' +
          F.escapeHTML(size.label) + ":" + size.stock + "</span>"
        );
      })
      .join("");

    return (
      '<article class="card" data-product="' +
      product.id +
      '">' +
      '<div class="card__media">' +
      (product.badge ? '<span class="card__badge">' + F.escapeHTML(product.badge) + "</span>" : "") +
      '<a href="product.html?id=' +
      product.id +
      '" aria-label="' +
      F.escapeHTML(product.name) +
      '">' +
      '<img class="card__pic" src="' +
      F.escapeHTML(product.image) +
      '" alt="' +
      F.escapeHTML(product.name) +
      '" loading="lazy">' +
      "</a>" +
      '<button type="button" class="quick-add" data-quick-toggle="' +
      product.id +
      '" aria-label="Быстро добавить: ' +
      F.escapeHTML(product.name) +
      '" aria-expanded="false"' +
      (hasStock ? "" : " disabled") +
      ">+</button>" +
      '<div class="quick-sizes" data-quick-panel="' +
      product.id +
      '">' +
      '<span class="quick-sizes__label">' +
      (hasStock ? "Выберите размер (остаток)" : "Нет в наличии") +
      "</span>" +
      '<div class="quick-sizes__list">' +
      sizes +
      "</div>" +
      "</div>" +
      "</div>" +
      '<a class="card__meta" href="product.html?id=' +
      product.id +
      '">' +
      '<span class="card__name">' +
      F.escapeHTML(product.name) +
      "</span>" +
      '<span class="card__price">' +
      F.formatPrice(product.price) +
      "</span>" +
      "</a>" +
      '<div class="card__sizes">' + sizePills + "</div>" +
      "</article>"
    );
  };

  function closeQuickPanels(except) {
    document.querySelectorAll("[data-quick-panel].is-open").forEach(function (panel) {
      if (panel !== except) {
        panel.classList.remove("is-open");
        var card = panel.closest(".card");
        var toggle = card && card.querySelector("[data-quick-toggle]");
        if (toggle) toggle.setAttribute("aria-expanded", "false");
      }
    });
  }

  function buildSearch() {
    var overlay = document.createElement("div");
    overlay.className = "overlay";
    overlay.id = "search-overlay";
    overlay.hidden = true;
    overlay.innerHTML =
      '<div class="sheet" role="dialog" aria-modal="true" aria-label="Поиск по магазину">' +
      '<div class="sheet__head">' +
      '<span class="sheet__title">Поиск</span>' +
      '<button type="button" class="sheet__close" data-search-close aria-label="Закрыть поиск">' +
      '<svg viewBox="0 0 24 24"><path d="M5 5l14 14M19 5L5 19"/></svg>' +
      "</button>" +
      "</div>" +
      '<label class="sr-only" for="search-input">Поиск по магазину</label>' +
      '<input class="search-input" id="search-input" type="search" placeholder="Название или категория" autocomplete="off">' +
      '<div class="search-results" data-search-results></div>' +
      "</div>";

    document.body.appendChild(overlay);

    var input = overlay.querySelector(".search-input");
    var results = overlay.querySelector("[data-search-results]");

    function render(query) {
      var value = query.trim().toLowerCase();
      var list = F.PRODUCTS.filter(function (product) {
        if (!value) return true;
        var haystack = [
          product.name,
          product.color,
          F.CATEGORY_LABELS[product.category],
          product.description
        ]
          .join(" ")
          .toLowerCase();
        return haystack.indexOf(value) !== -1;
      });

      if (!list.length) {
        results.innerHTML = '<p class="search-empty">Ничего не найдено. Попробуйте другое название.</p>';
        return;
      }

      results.innerHTML = list
        .map(function (product) {
          return (
            '<a class="search-result" href="product.html?id=' +
            product.id +
            '">' +
            '<span class="search-result__pic"><img src="' +
            product.image +
            '" alt=""></span>' +
            '<span><span class="search-result__name">' +
            product.name +
            '</span><span class="search-result__meta">' +
            F.CATEGORY_LABELS[product.category] +
            " · " +
            product.color +
            "</span></span>" +
            '<span class="search-result__price">' +
            F.formatPrice(product.price) +
            "</span>" +
            "</a>"
          );
        })
        .join("");
    }

    function open() {
      overlay.hidden = false;
      document.body.classList.add("is-locked");
      render(input.value);
      setTimeout(function () {
        input.focus();
      }, 60);
    }

    function close() {
      overlay.hidden = true;
      document.body.classList.remove("is-locked");
    }

    input.addEventListener("input", function () {
      render(input.value);
    });
    overlay.querySelector("[data-search-close]").addEventListener("click", close);
    overlay.addEventListener("click", function (event) {
      if (event.target === overlay) close();
    });

    overlay._close = close;
    F.openSearch = open;
  }

  function buildMenu() {
    var overlay = document.createElement("div");
    overlay.className = "overlay menu-overlay";
    overlay.id = "menu-overlay";
    overlay.hidden = true;
    overlay.innerHTML =
      '<div class="menu-panel" role="dialog" aria-modal="true" aria-label="Меню">' +
      '<div class="menu-panel__head"><span>Меню</span>' +
      '<button type="button" class="icon-btn" data-menu-close aria-label="Закрыть меню">' +
      '<svg viewBox="0 0 24 24"><path d="M5 5l14 14M19 5L5 19"/></svg>' +
      "</button></div>" +
      '<nav class="menu-links">' +
      '<a href="index.html#collection">Весь каталог</a>' +
      '<a href="category-top.html">Верх</a>' +
      '<a href="category-bottom.html">Низ</a>' +
      '<a href="category-accessories.html">Аксессуары</a>' +
      '<a href="contacts.html">Контакты</a>' +
      '<a href="cart.html">Корзина</a>' +
      "</nav>" +
      '<div class="menu-panel__foot">Москва, Дизайн-завод «Флакон»<br>Ежедневно, 12:00–21:00</div>' +
      "</div>";

    document.body.appendChild(overlay);

    function close() {
      overlay.hidden = true;
      document.body.classList.remove("is-locked");
    }

    overlay.querySelector("[data-menu-close]").addEventListener("click", close);
    overlay.addEventListener("click", function (event) {
      if (event.target === overlay) close();
    });

    overlay._close = close;
    F.openMenu = function () {
      overlay.hidden = false;
      document.body.classList.add("is-locked");
    };
  }

  function initQuickAdd() {
    document.addEventListener("click", function (event) {
      var toggle = event.target.closest("[data-quick-toggle]");
      if (toggle) {
        event.preventDefault();
        var card = toggle.closest(".card");
        var panel = card && card.querySelector("[data-quick-panel]");
        if (!panel) return;
        var willOpen = !panel.classList.contains("is-open");
        closeQuickPanels(panel);
        panel.classList.toggle("is-open", willOpen);
        toggle.setAttribute("aria-expanded", willOpen ? "true" : "false");
        return;
      }

      var sizeButton = event.target.closest("[data-quick-size]");
      if (sizeButton) {
        event.preventDefault();
        var productCard = sizeButton.closest(".card");
        var productId = productCard && productCard.dataset.product;
        if (!productId) return;
        var result = F.addToCart(productId, sizeButton.dataset.quickSize, 1);
        if (result.ok) {
          var product = F.getProduct(productId);
          F.toast(product.name + " · " + sizeButton.dataset.quickSize + " в корзине");
          closeQuickPanels();
        } else {
          F.toast(result.message);
        }
        return;
      }

      if (!event.target.closest(".card")) {
        closeQuickPanels();
      }
    });
  }

  function injectAccountLink() {
    var actions = document.querySelector(".header-actions");
    if (!actions || actions.querySelector("[data-account-link]")) return;

    var user = F.getUser ? F.getUser() : null;
    var link = document.createElement("a");
    link.className = "icon-btn";
    link.dataset.accountLink = "";
    link.href = user ? (user.role === "ADMIN" ? "admin.html" : "account.html") : "login.html";
    link.title = user ? user.name : "Вход и регистрация";
    link.setAttribute("aria-label", link.title);
    link.innerHTML =
      '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5"/></svg>';

    var cart = actions.querySelector(".cart-btn");
    actions.insertBefore(link, cart || null);
  }

  function initHeader() {
    injectAccountLink();
    F.updateCartCount();

    document.querySelectorAll("[data-open-search]").forEach(function (button) {
      button.addEventListener("click", function () {
        if (F.openSearch) F.openSearch();
      });
    });

    document.querySelectorAll("[data-open-menu]").forEach(function (button) {
      button.addEventListener("click", function () {
        if (F.openMenu) F.openMenu();
      });
    });

    var header = document.querySelector(".site-header");
    if (header) {
      var onScroll = function () {
        header.classList.toggle("is-scrolled", window.scrollY > 8);
      };
      onScroll();
      window.addEventListener("scroll", onScroll, { passive: true });
    }

    document.querySelectorAll("[data-year]").forEach(function (node) {
      node.textContent = String(new Date().getFullYear());
    });
  }

  document.addEventListener("keydown", function (event) {
    if (event.key !== "Escape") return;
    var search = document.getElementById("search-overlay");
    var menu = document.getElementById("menu-overlay");
    if (search && !search.hidden && search._close) search._close();
    else if (menu && !menu.hidden && menu._close) menu._close();
    else {
      var modal = Array.prototype.find.call(
        document.querySelectorAll(".modal"),
        function (node) {
          return !node.hidden;
        }
      );
      if (modal) {
        modal.hidden = true;
        document.body.classList.remove("is-locked");
      }
    }
  });

  document.addEventListener("DOMContentLoaded", function () {
    buildSearch();
    buildMenu();
    initQuickAdd();
    initHeader();

    var ready = F.ensureCatalog ? F.ensureCatalog() : Promise.resolve(F.PRODUCTS);
    ready.finally(function () {
      injectAccountLink();
      F.updateCartCount();
      window.dispatchEvent(new CustomEvent("forma:ready"));
    });
  });
})();
