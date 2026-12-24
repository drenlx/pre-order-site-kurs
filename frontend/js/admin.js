(function () {
  var F = window.FORMA;
  var root = document.getElementById("admin-root");
  var user = null;

  var state = {
    tab: "preorders",
    preorders: [],
    preordersLoaded: false,
    filter: "",
    products: [],
    productsLoaded: false,
    users: [],
    usersLoaded: false,
    promocodes: [],
    promocodesLoaded: false,
    categories: [],
    report: null,
    from: "",
    to: ""
  };

  var PREORDER_STATUSES = ["NEW", "CONFIRMED", "READY", "COMPLETED", "CANCELLED"];
  var PRODUCT_STATUSES = ["ACTIVE", "COMING_SOON", "SOLD_OUT", "INACTIVE"];

  function isoDate(date) {
    var local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
    return local.toISOString().slice(0, 10);
  }

  function defaultFrom() {
    var date = new Date();
    date.setDate(date.getDate() - 29);
    return isoDate(date);
  }

  function redirectToLogin() {
    window.location.href = "login.html?next=" + encodeURIComponent("admin.html");
  }

  function setContent(html) {
    var content = document.getElementById("admin-content");
    if (content) content.innerHTML = html;
  }

  function showPanelError(message, tab) {
    setContent(
      '<div class="empty-state">' +
      '<h3 class="empty-state__title">Не удалось загрузить данные</h3>' +
      "<p>" + F.escapeHTML(message) + "</p>" +
      '<button type="button" class="btn btn--black" data-retry-tab="' + tab + '">Повторить</button>' +
      "</div>"
    );
  }

  function handleError(error) {
    if (error.status === 401) {
      F.clearSession();
      redirectToLogin();
      return;
    }
    if (error.status === 403) {
      F.toast("Недостаточно прав");
      window.location.href = "account.html";
      return;
    }
    showPanelError(error.message, state.tab);
  }

  function renderShell() {
    root.innerHTML =
      '<div class="admin-bar">' +
      '<div class="admin-tabs" role="tablist" aria-label="Разделы админ-панели">' +
      '<button type="button" class="admin-tab is-active" data-tab="preorders" role="tab">Предзаказы</button>' +
      '<button type="button" class="admin-tab" data-tab="products" role="tab">Товары</button>' +
      '<button type="button" class="admin-tab" data-tab="promocodes" role="tab">Промокоды</button>' +
      '<button type="button" class="admin-tab" data-tab="users" role="tab">Пользователи</button>' +
      '<button type="button" class="admin-tab" data-tab="report" role="tab">Отчётность</button>' +
      "</div>" +
      '<div class="admin-bar__actions">' +
      '<span class="admin-user">' + F.escapeHTML(user.name) + "</span>" +
      '<a class="link-button" href="account.html">Кабинет</a>' +
      '<button type="button" class="link-button" data-logout>Выйти</button>' +
      "</div>" +
      "</div>" +
      '<div id="admin-content"></div>';
  }

  function syncTabs() {
    root.querySelectorAll("[data-tab]").forEach(function (tab) {
      var active = tab.dataset.tab === state.tab;
      tab.classList.toggle("is-active", active);
      tab.setAttribute("aria-selected", active ? "true" : "false");
    });
  }

  function showTab(tab) {
    state.tab = tab;
    syncTabs();

    if (tab === "preorders") {
      if (state.preordersLoaded) renderPreorders();
      else loadPreorders();
    } else if (tab === "products") {
      if (state.productsLoaded) renderProducts();
      else loadProducts();
    } else if (tab === "promocodes") {
      if (state.promocodesLoaded) renderPromoCodes();
      else loadPromoCodes();
    } else if (tab === "users") {
      if (state.usersLoaded) renderUsers();
      else loadUsers();
    } else {
      renderReport();
      if (!state.report && !state.reportLoading) loadReport();
    }
  }

  function loadPreorders() {
    setContent('<p class="account-loading">Загружаем предзаказы…</p>');
    return F.api.adminPreorders()
      .then(function (orders) {
        state.preorders = orders;
        state.preordersLoaded = true;
        if (state.tab === "preorders") renderPreorders();
      })
      .catch(function (error) {
        if (error.status === 401 || error.status === 403) handleError(error);
        else showPanelError(error.message, "preorders");
      });
  }

  function preorderActions(order) {
    var actions = [];
    if (order.status === "NEW") {
      actions.push('<button type="button" class="btn-mini" data-order-action="' + order.id + '" data-next="CONFIRMED">Подтвердить</button>');
      actions.push('<button type="button" class="btn-mini btn-mini--danger" data-order-action="' + order.id + '" data-next="CANCELLED">Отменить</button>');
    } else if (order.status === "CONFIRMED") {
      actions.push('<button type="button" class="btn-mini" data-order-action="' + order.id + '" data-next="READY">Готов к выдаче</button>');
      actions.push('<button type="button" class="btn-mini btn-mini--danger" data-order-action="' + order.id + '" data-next="CANCELLED">Отменить</button>');
    } else if (order.status === "READY") {
      actions.push('<button type="button" class="btn-mini" data-order-action="' + order.id + '" data-next="COMPLETED">Завершить</button>');
    } else {
      actions.push('<span class="table-muted">—</span>');
    }
    return '<div class="row-actions">' + actions.join("") + "</div>";
  }

  function renderPreorders() {
    var filtered = state.preorders.filter(function (order) {
      return !state.filter || order.status === state.filter;
    });

    var options = ['<option value="">Все статусы</option>']
      .concat(PREORDER_STATUSES.map(function (status) {
        return '<option value="' + status + '"' + (state.filter === status ? " selected" : "") + ">" +
          F.statusLabel(status) + "</option>";
      }))
      .join("");

    var rows = filtered.map(function (order) {
      return (
        "<tr>" +
        '<td><strong>№ ' + order.id + "</strong><br><span class=\"table-muted\">" + F.formatDateTime(order.createdAt) + "</span></td>" +
        '<td><span class="table-strong">' + F.escapeHTML(order.userName) + "</span><br><span class=\"table-muted\">" + F.escapeHTML(order.userEmail) + "</span></td>" +
        '<td><div class="table-product"><img src="' + F.escapeHTML(order.productImage || "assets/favicon.svg") + '" alt=""><span>' +
          F.escapeHTML(order.productName) + '</span></div><span class="table-muted">' + F.escapeHTML(order.comment || "") + "</span></td>" +
        "<td>" + order.quantity + "</td>" +
        "<td>" + F.formatPrice(order.totalPrice) +
          (order.promoCode ? '<br><span class="promo-tag">' + F.escapeHTML(order.promoCode) + " −" + F.formatPrice(order.discountAmount) + "</span>" : "") + "</td>" +
        '<td><span class="' + F.statusClass(order.status) + '">' + F.escapeHTML(order.statusLabel) + "</span></td>" +
        "<td>" + preorderActions(order) + "</td>" +
        "</tr>"
      );
    }).join("");

    if (!rows) {
      rows = '<tr><td colspan="7"><div class="table-empty">Предзаказов с таким статусом нет</div></td></tr>';
    }

    setContent(
      '<div class="admin-toolbar">' +
      '<label class="inline-field"><span>Статус</span><select data-preorder-filter>' + options + "</select></label>" +
      '<span class="admin-count">Найдено: <b>' + filtered.length + "</b> из " + state.preorders.length + "</span>" +
      '<button type="button" class="btn-mini" data-refresh-preorders>Обновить</button>' +
      "</div>" +
      '<div class="table-wrap"><table class="data-table">' +
      "<thead><tr><th>Предзаказ</th><th>Клиент</th><th>Товар</th><th>Кол-во</th><th>Сумма</th><th>Статус</th><th>Действия</th></tr></thead>" +
      "<tbody>" + rows + "</tbody></table></div>"
    );
  }

  function loadProducts(forceCatalog) {
    setContent('<p class="account-loading">Загружаем товары…</p>');
    return Promise.all([F.ensureCatalog(Boolean(forceCatalog)), F.api.adminProducts(), F.api.getCategories()])
      .then(function (results) {
        state.products = results[1];
        state.categories = (results[2] && results[2].length) ? results[2] : (F.CATEGORIES || []);
        state.productsLoaded = true;
        if (state.tab === "products") renderProducts();
      })
      .catch(function (error) {
        if (error.status === 401 || error.status === 403) handleError(error);
        else showPanelError(error.message, "products");
      });
  }

  function productActions(product) {
    return (
      '<div class="row-actions">' +
      '<button type="button" class="btn-mini" data-replenish-product="' + product.id + '">Пополнить</button>' +
      '<button type="button" class="btn-mini" data-edit-product="' + product.id + '">Изменить</button>' +
      '<button type="button" class="btn-mini btn-mini--danger" data-delete-product="' + product.id + '">Удалить</button>' +
      "</div>"
    );
  }

  function renderProducts() {
    var rows = state.products.map(function (product) {
      var dates = product.preorderStartDate || product.preorderEndDate
        ? F.formatDate(product.preorderStartDate) + " — " + F.formatDate(product.preorderEndDate)
        : "—";
      var reserved = Number(product.reservedQuantity || 0);
      var sold = Number(product.soldQuantity || 0);
      var available = product.availableQuantity != null
        ? Number(product.availableQuantity)
        : Math.max(0, Number(product.stockLimit || 0) - reserved - sold);
      var sizeChips = (product.sizes || []).map(function (s) {
        return '<span class="size-pill' + (s.availableQuantity <= 0 ? " is-out" : "") + '">' +
          F.escapeHTML(s.label) + ": " + s.availableQuantity + "/" + s.stockLimit + "</span>";
      }).join("");
      return (
        "<tr>" +
        "<td>" + product.id + "</td>" +
        '<td><div class="table-product"><img src="' + F.escapeHTML(product.imageUrl || "assets/favicon.svg") + '" alt=""><span>' +
          F.escapeHTML(product.name) + "</span></div></td>" +
        "<td>" + F.escapeHTML(product.categoryName) + "</td>" +
        "<td>" + F.formatPrice(product.price) + "</td>" +
        '<td><strong>' + available + "</strong> из " + product.stockLimit +
          '<div class="admin-size-pills">' + sizeChips + "</div></td>" +
        '<td><span class="' + F.statusClass(product.status) + '">' + F.escapeHTML(product.statusLabel) + "</span></td>" +
        '<td><span class="table-muted">' + dates + "</span></td>" +
        "<td>" + productActions(product) + "</td>" +
        "</tr>"
      );
    }).join("");

    if (!rows) {
      rows = '<tr><td colspan="8"><div class="table-empty">В каталоге пока нет товаров</div></td></tr>';
    }

    setContent(
      '<div class="admin-toolbar">' +
      '<button type="button" class="btn btn--black btn--compact" data-add-product>Добавить товар</button>' +
      '<span class="admin-count">Всего товаров: <b>' + state.products.length + "</b></span>" +
      '<button type="button" class="btn-mini" data-refresh-products>Обновить</button>' +
      "</div>" +
      '<div class="table-wrap"><table class="data-table">' +
      "<thead><tr><th>ID</th><th>Товар</th><th>Категория</th><th>Цена</th><th>Остатки по размерам</th><th>Статус</th><th>Приём</th><th>Действия</th></tr></thead>" +
      "<tbody>" + rows + "</tbody></table></div>"
    );
  }

  function buildReplenishModal(product) {
    var old = document.getElementById("replenish-modal");
    if (old) old.remove();

    var modal = document.createElement("div");
    modal.className = "modal";
    modal.id = "replenish-modal";
    modal.setAttribute("role", "dialog");
    modal.setAttribute("aria-modal", "true");
    modal.setAttribute("aria-label", "Пополнение размеров");

    function renderInner(currentProduct) {
      var rows = (currentProduct.sizes || []).map(function (s) {
        return (
          "<tr>" +
          "<td><strong>" + F.escapeHTML(s.label) + "</strong></td>" +
          "<td>" + s.stockLimit + "</td>" +
          "<td>" + s.reservedQuantity + "</td>" +
          "<td>" + s.soldQuantity + "</td>" +
          "<td><strong>" + s.availableQuantity + "</strong></td>" +
          '<td><div class="replenish-controls">' +
          '<button type="button" class="btn-mini" data-quick-replenish="' + F.escapeHTML(s.label) + '" data-amount="1">+1</button>' +
          '<button type="button" class="btn-mini" data-quick-replenish="' + F.escapeHTML(s.label) + '" data-amount="5">+5</button>' +
          '<input type="number" class="replenish-input" value="3" min="-50" max="500" data-custom-input="' + F.escapeHTML(s.label) + '" aria-label="Количество">' +
          '<button type="button" class="btn-mini" data-custom-replenish="' + F.escapeHTML(s.label) + '">Добавить</button>' +
          "</div></td>" +
          "</tr>"
        );
      }).join("");

      var sampleSize = (currentProduct.sizes && currentProduct.sizes[0]) ? currentProduct.sizes[0].label : "M";
      var sqlExample = "CALL sp_replenish_size(" + currentProduct.id + ", '" + sampleSize + "', 5);";

      modal.innerHTML =
        '<div class="modal__box modal__box--wide">' +
        '<div class="modal__head"><div>' +
        '<div class="modal__title">Пополнение размеров: ' + F.escapeHTML(currentProduct.name) + "</div>" +
        '<div class="modal__sub">Всего доступно: ' + currentProduct.availableQuantity + " из " + currentProduct.stockLimit + " шт.</div>" +
        "</div>" +
        '<button type="button" class="modal__close" data-replenish-close aria-label="Закрыть">' +
        '<svg viewBox="0 0 24 24"><path d="M5 5l14 14M19 5L5 19"/></svg></button></div>' +
        '<div class="table-wrap"><table class="data-table data-table--compact">' +
        "<thead><tr><th>Размер</th><th>Лимит</th><th>Резерв</th><th>Выдано</th><th>Остаток</th><th>Пополнить</th></tr></thead>" +
        "<tbody>" + rows + "</tbody></table></div>" +
        '<form class="add-size-form" id="add-size-form">' +
        '<div class="add-size-form__title">Добавить новый размер или пополнить по названию</div>' +
        '<div class="add-size-form__row">' +
        '<input type="text" name="sizeLabel" maxlength="20" placeholder="Например: XXL" required>' +
        '<input type="number" name="amount" min="1" max="500" value="5" required>' +
        '<button type="submit" class="btn btn--black btn--compact">Добавить</button>' +
        "</div>" +
        "</form>" +
        '<div class="sql-hint">' +
        '<span>SQL-пополнение в phpMyAdmin (БД <code>forma_v3</code>):</span>' +
        "<code>" + F.escapeHTML(sqlExample) + "</code>" +
        "</div>" +
        '<div class="form-status" id="replenish-status" hidden></div>' +
        "</div>";

      modal.querySelectorAll("[data-replenish-close]").forEach(function (btn) {
        btn.addEventListener("click", close);
      });

      function doReplenish(sizeLabel, amount) {
        var st = modal.querySelector("#replenish-status");
        if (!amount || Number(amount) === 0) {
          st.className = "form-status is-error";
          st.textContent = "Укажите ненулевое количество";
          st.hidden = false;
          return;
        }
        F.api.replenishSize(currentProduct.id, sizeLabel, Number(amount))
          .then(function (updated) {
            F.toast("Размер " + sizeLabel + " обновлён (" + (Number(amount) > 0 ? "+" : "") + amount + " шт.)");
            var idx = state.products.findIndex(function (p) { return p.id === updated.id; });
            if (idx !== -1) state.products[idx] = updated;
            renderProducts();
            if (F.ensureCatalog) F.ensureCatalog(true).catch(function () {});
            renderInner(updated);
          })
          .catch(function (error) {
            st.className = "form-status is-error";
            st.textContent = error.message;
            st.hidden = false;
          });
      }

      modal.querySelectorAll("[data-quick-replenish]").forEach(function (btn) {
        btn.addEventListener("click", function () {
          doReplenish(btn.dataset.quickReplenish, Number(btn.dataset.amount));
        });
      });

      modal.querySelectorAll("[data-custom-replenish]").forEach(function (btn) {
        btn.addEventListener("click", function () {
          var label = btn.dataset.customReplenish;
          var input = modal.querySelector('[data-custom-input="' + label + '"]');
          doReplenish(label, input ? Number(input.value) : 0);
        });
      });

      var addForm = modal.querySelector("#add-size-form");
      if (addForm) {
        addForm.addEventListener("submit", function (event) {
          event.preventDefault();
          var label = addForm.elements.sizeLabel.value.trim();
          var amount = Number(addForm.elements.amount.value);
          if (!label || !amount) return;
          doReplenish(label, amount);
        });
      }
    }

    function close() {
      modal.remove();
      document.body.classList.remove("is-locked");
    }

    modal.addEventListener("click", function (event) {
      if (event.target === modal) close();
    });

    document.body.appendChild(modal);
    document.body.classList.add("is-locked");
    renderInner(product);
  }

  function loadUsers() {
    setContent('<p class="account-loading">Загружаем пользователей…</p>');
    return F.api.adminUsers()
      .then(function (users) {
        state.users = users;
        state.usersLoaded = true;
        if (state.tab === "users") renderUsers();
      })
      .catch(function (error) {
        if (error.status === 401 || error.status === 403) handleError(error);
        else showPanelError(error.message, "users");
      });
  }

  function renderUsers() {
    var rows = state.users.map(function (account) {
      var isAdmin = account.role === "ADMIN";
      return (
        "<tr>" +
        "<td>" + account.id + "</td>" +
        '<td><span class="table-strong">' + F.escapeHTML(account.name) + "</span></td>" +
        "<td>" + F.escapeHTML(account.email) + "</td>" +
        '<td><span class="' + F.statusClass(isAdmin ? "ADMIN" : "CLIENT") + '">' + F.escapeHTML(account.roleLabel) + "</span></td>" +
        "<td><strong>" + account.preordersCount + '</strong> <span class="table-muted">(активных: ' + account.activePreordersCount + ")</span></td>" +
        '<td><span class="table-muted">' + F.formatDateTime(account.createdAt) + "</span></td>" +
        "</tr>"
      );
    }).join("");

    if (!rows) {
      rows = '<tr><td colspan="6"><div class="table-empty">Зарегистрированных пользователей нет</div></td></tr>';
    }

    setContent(
      '<div class="admin-toolbar">' +
      '<span class="admin-count">Зарегистрировано аккаунтов: <b>' + state.users.length + "</b></span>" +
      '<button type="button" class="btn-mini" data-refresh-users>Обновить</button>' +
      '<a class="btn-mini btn-mini--ghost" href="http://localhost/phpmyadmin/index.php?route=/database/structure&db=forma_v3" target="_blank" rel="noopener">Открыть forma_v3 в phpMyAdmin</a>' +
      "</div>" +
      '<div class="table-wrap"><table class="data-table">' +
      "<thead><tr><th>ID</th><th>Имя</th><th>Email (логин)</th><th>Роль</th><th>Предзаказы</th><th>Регистрация</th></tr></thead>" +
      "<tbody>" + rows + "</tbody></table></div>" +
      '<p class="table-muted" style="margin-top:14px">Пароли пользователей хранятся в таблице <code>users</code> базы данных исключительно в виде BCrypt-хэшей и никогда не передаются в открытом виде.</p>'
    );
  }

  function buildProductModal(product) {
    var isEdit = Boolean(product);
    var existingSizeStr = "";
    if (product && Array.isArray(product.sizes) && product.sizes.length) {
      existingSizeStr = product.sizes.map(function (s) {
        return s.label + ":" + s.stockLimit;
      }).join(", ");
    } else if (product && product.size) {
      existingSizeStr = product.size;
    }
    var data = product || {
      name: "",
      description: "",
      categoryId: state.categories[0] ? state.categories[0].id : "",
      price: "",
      size: "S, M, L",
      color: "",
      stockLimit: 10,
      preorderStartDate: "",
      preorderEndDate: "",
      arrivalDate: "",
      status: "ACTIVE",
      imageUrl: ""
    };

    var categoryOptions = state.categories.map(function (category) {
      return '<option value="' + category.id + '"' + (String(category.id) === String(data.categoryId) ? " selected" : "") + ">" +
        F.escapeHTML(category.name) + "</option>";
    }).join("");

    var statusOptions = PRODUCT_STATUSES.map(function (status) {
      return '<option value="' + status + '"' + (data.status === status ? " selected" : "") + ">" +
        F.statusLabel(status) + "</option>";
    }).join("");

    var old = document.getElementById("product-modal");
    if (old) old.remove();

    var modal = document.createElement("div");
    modal.className = "modal";
    modal.id = "product-modal";
    modal.setAttribute("role", "dialog");
    modal.setAttribute("aria-modal", "true");
    modal.setAttribute("aria-label", isEdit ? "Редактирование товара" : "Новый товар");
    modal.innerHTML =
      '<div class="modal__box modal__box--wide">' +
      '<div class="modal__head"><div><div class="modal__title">' + (isEdit ? "Редактирование товара" : "Новый товар") + "</div>" +
      '<div class="modal__sub">Заполните карточку товара для каталога</div></div>' +
      '<button type="button" class="modal__close" data-product-close aria-label="Закрыть">' +
      '<svg viewBox="0 0 24 24"><path d="M5 5l14 14M19 5L5 19"/></svg></button></div>' +
      '<form id="product-form" novalidate>' +
      '<div class="field-grid">' +
      '<div class="field field--full"><label for="pf-name">Название</label><input id="pf-name" name="name" type="text" maxlength="200" value="' + F.escapeHTML(data.name) + '"><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-category">Категория</label><select id="pf-category" name="categoryId">' + categoryOptions + '</select><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-status">Статус</label><select id="pf-status" name="status">' + statusOptions + "</select></div>" +
      '<div class="field"><label for="pf-price">Цена, ₽</label><input id="pf-price" name="price" type="number" min="1" step="0.01" value="' + F.escapeHTML(String(data.price)) + '"><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-stock">Общий лимит предзаказа</label><input id="pf-stock" name="stockLimit" type="number" min="0" step="1" value="' + F.escapeHTML(String(data.stockLimit)) + '"><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-size">Размеры (или S:3, M:5, L:4)</label><input id="pf-size" name="size" type="text" maxlength="100" placeholder="S, M, L или S:3, M:5, L:4" value="' + F.escapeHTML(isEdit ? existingSizeStr : (data.size || "")) + '"><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-color">Цвет</label><input id="pf-color" name="color" type="text" maxlength="50" value="' + F.escapeHTML(data.color || "") + '"><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-start">Начало предзаказа</label><input id="pf-start" name="preorderStartDate" type="date" value="' + F.escapeHTML(data.preorderStartDate || "") + '"><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-end">Конец предзаказа</label><input id="pf-end" name="preorderEndDate" type="date" value="' + F.escapeHTML(data.preorderEndDate || "") + '"><span class="field__error"></span></div>' +
      '<div class="field"><label for="pf-arrival">Поступление</label><input id="pf-arrival" name="arrivalDate" type="date" value="' + F.escapeHTML(data.arrivalDate || "") + '"><span class="field__error"></span></div>' +
      '<div class="field field--full">' +
      '<label for="pf-image">Фото товара</label>' +
      '<div class="upload-field">' +
      '<div class="upload-preview"><img id="pf-image-preview" src="' + F.escapeHTML(data.imageUrl || "assets/favicon.svg") + '" alt="Превью"></div>' +
      '<div class="upload-controls">' +
      '<div class="upload-controls__row">' +
      '<label class="btn btn--outline btn--compact upload-pick" for="pf-image-file">Выбрать файл с компьютера</label>' +
      '<input id="pf-image-file" type="file" accept="image/png,image/jpeg,image/webp,image/svg+xml,image/gif" hidden>' +
      '<span class="upload-hint" id="pf-upload-status">PNG, JPG, WEBP, SVG до 5 МБ</span>' +
      "</div>" +
      '<input id="pf-image" name="imageUrl" type="text" maxlength="500" placeholder="или вставьте URL / assets/products/tee-grid.svg" value="' + F.escapeHTML(data.imageUrl || "") + '">' +
      "</div>" +
      "</div>" +
      '<span class="field__error"></span></div>' +
      '<div class="field field--full"><label for="pf-description">Описание</label><textarea id="pf-description" name="description" rows="4">' + F.escapeHTML(data.description || "") + "</textarea></div>" +
      "</div>" +
      '<div class="form-status" id="product-form-status" hidden></div>' +
      '<div class="modal__actions">' +
      '<button type="button" class="btn btn--outline" data-product-close>Отмена</button>' +
      '<button type="submit" class="btn btn--black">' + (isEdit ? "Сохранить" : "Создать товар") + "</button>" +
      "</div>" +
      "</form>" +
      "</div>";

    document.body.appendChild(modal);
    document.body.classList.add("is-locked");

    function close() {
      modal.remove();
      document.body.classList.remove("is-locked");
    }

    modal.querySelectorAll("[data-product-close]").forEach(function (button) {
      button.addEventListener("click", close);
    });
    modal.addEventListener("click", function (event) {
      if (event.target === modal) close();
    });

    var form = modal.querySelector("#product-form");
    var formStatus = modal.querySelector("#product-form-status");
    var submit = form.querySelector("button[type=submit]");
    var submitText = submit.textContent;
    var fileInput = modal.querySelector("#pf-image-file");
    var imageInput = modal.querySelector("#pf-image");
    var previewImg = modal.querySelector("#pf-image-preview");
    var uploadStatus = modal.querySelector("#pf-upload-status");
    var uploading = false;

    imageInput.addEventListener("input", function () {
      var val = imageInput.value.trim();
      previewImg.src = val || "assets/favicon.svg";
    });

    fileInput.addEventListener("change", function () {
      var file = fileInput.files && fileInput.files[0];
      if (!file) return;
      if (file.size > 5 * 1024 * 1024) {
        uploadStatus.textContent = "Файл больше 5 МБ";
        uploadStatus.classList.add("is-error");
        return;
      }
      uploading = true;
      uploadStatus.classList.remove("is-error");
      uploadStatus.textContent = "Загружаем " + file.name + "…";
      submit.disabled = true;

      var reader = new FileReader();
      reader.onload = function () {
        var dataUrl = String(reader.result || "");
        previewImg.src = dataUrl;
        F.api.uploadImage(file.name, dataUrl)
          .then(function (res) {
            imageInput.value = res.url;
            previewImg.src = res.url;
            uploadStatus.textContent = "Загружено: " + file.name;
            uploading = false;
            submit.disabled = false;
          })
          .catch(function (err) {
            uploadStatus.textContent = "Ошибка: " + err.message;
            uploadStatus.classList.add("is-error");
            uploading = false;
            submit.disabled = false;
          });
      };
      reader.onerror = function () {
        uploadStatus.textContent = "Не удалось прочитать файл";
        uploadStatus.classList.add("is-error");
        uploading = false;
        submit.disabled = false;
      };
      reader.readAsDataURL(file);
    });

    function clearErrors() {
      form.querySelectorAll(".field.has-error").forEach(function (el) {
        el.classList.remove("has-error");
        var err = el.querySelector(".field__error");
        if (err) err.textContent = "";
      });
    }

    function fail(message) {
      formStatus.className = "form-status is-error";
      formStatus.textContent = message;
      formStatus.hidden = false;
      submit.disabled = false;
      submit.textContent = submitText;
    }

    form.addEventListener("submit", function (event) {
      event.preventDefault();
      if (uploading) return fail("Дождитесь завершения загрузки изображения");
      formStatus.hidden = true;
      clearErrors();

      var values = {
        name: form.elements.name.value.trim(),
        description: form.elements.description.value.trim(),
        categoryId: Number(form.elements.categoryId.value),
        price: form.elements.price.value,
        stockLimit: form.elements.stockLimit.value,
        size: form.elements.size.value.trim(),
        color: form.elements.color.value.trim(),
        status: form.elements.status.value,
        imageUrl: form.elements.imageUrl.value.trim(),
        preorderStartDate: form.elements.preorderStartDate.value || null,
        preorderEndDate: form.elements.preorderEndDate.value || null,
        arrivalDate: form.elements.arrivalDate.value || null
      };

      if (!values.name) return fail("Укажите название товара");
      if (!values.categoryId) return fail("Выберите категорию");
      if (values.price === "" || Number(values.price) <= 0) return fail("Цена должна быть больше нуля");
      if (values.stockLimit === "" || Number(values.stockLimit) < 0) return fail("Укажите корректный лимит");
      if (values.preorderStartDate && values.preorderEndDate && values.preorderEndDate < values.preorderStartDate) {
        return fail("Дата окончания предзаказа раньше даты начала");
      }
      if (values.preorderEndDate && values.arrivalDate && values.arrivalDate < values.preorderEndDate) {
        return fail("Дата поступления не может быть раньше окончания предзаказа");
      }

      var payload = {
        name: values.name,
        description: values.description || null,
        categoryId: values.categoryId,
        price: Number(values.price),
        size: values.size || null,
        color: values.color || null,
        stockLimit: Number(values.stockLimit),
        preorderStartDate: values.preorderStartDate,
        preorderEndDate: values.preorderEndDate,
        arrivalDate: values.arrivalDate,
        status: values.status,
        imageUrl: values.imageUrl || null
      };

      submit.disabled = true;
      submit.textContent = "Сохраняем…";

      var request = isEdit
        ? F.api.updateProduct(data.id, payload)
        : F.api.createProduct(payload);

      request
        .then(function () {
          close();
          F.toast(isEdit ? "Товар обновлён" : "Товар создан");
          return loadProducts(true);
        })
        .catch(function (error) {
          var detailMsgs = [];
          if (error.details) {
            Object.keys(error.details).forEach(function (name) {
              detailMsgs.push(error.details[name]);
              var input = form.elements[name];
              if (input && input.closest(".field")) {
                var wrapper = input.closest(".field");
                wrapper.classList.add("has-error");
                var errorNode = wrapper.querySelector(".field__error");
                if (errorNode) errorNode.textContent = error.details[name];
              }
            });
          }
          fail(detailMsgs.length ? detailMsgs.join(". ") : error.message);
        });
    });
  }

  function renderReport() {
    var report = state.report;
    var toolbar =
      '<div class="admin-toolbar admin-toolbar--wrap">' +
      '<label class="inline-field"><span>С</span><input type="date" data-report-from value="' + F.escapeHTML(state.from || defaultFrom()) + '"></label>' +
      '<label class="inline-field"><span>По</span><input type="date" data-report-to value="' + F.escapeHTML(state.to || isoDate(new Date())) + '"></label>' +
      '<button type="button" class="btn-mini" data-report-build>Сформировать</button>' +
      (report ? '<button type="button" class="btn-mini btn-mini--ghost" data-report-csv>Скачать CSV</button>' : "") +
      "</div>";

    if (!report) {
      setContent(
        toolbar +
        '<div class="empty-state"><h3 class="empty-state__title">Отчёт ещё не сформирован</h3>' +
        "<p>Выберите период и нажмите «Сформировать».</p></div>"
      );
      return;
    }

    var dailyMax = report.daily.reduce(function (max, day) {
      return Math.max(max, day.count);
    }, 1);

    var chart = report.daily.map(function (day) {
      var height = Math.max(day.count ? 6 : 0, Math.round((day.count / dailyMax) * 100));
      return '<span class="report-bar" style="height:' + height + '%" title="' +
        F.formatDate(day.date) + ": " + day.count + '"></span>';
    }).join("");

    var statusRows = Object.keys(report.byStatus).map(function (status) {
      return "<tr><td><span class=\"" + F.statusClass(status) + "\">" + F.statusLabel(status) + "</span></td><td>" +
        report.byStatus[status] + "</td></tr>";
    }).join("");

    var topRows = report.topProducts.length
      ? report.topProducts.map(function (product, index) {
          return "<tr><td>" + (index + 1) + "</td><td>" + F.escapeHTML(product.productName) + "</td><td>" +
            product.quantity + "</td><td>" + F.formatPrice(product.amount) + "</td></tr>";
        }).join("")
      : '<tr><td colspan="4"><div class="table-empty">Нет данных за период</div></td></tr>';

    setContent(
      toolbar +
      '<div class="report-cards">' +
      reportCard("Предзаказов", report.totalPreorders, "за период") +
      reportCard("Единиц товара", report.totalQuantity, "с учётом отменённых") +
      reportCard("Сумма", F.formatPrice(report.totalAmount), "без отменённых") +
      reportCard("Средний чек", F.formatPrice(report.averageOrderAmount), "по активным") +
      reportCard("Пользователей", report.registeredUsers, "в базе данных") +
      reportCard("Товаров", report.productsInCatalog, "в каталоге") +
      "</div>" +
      '<div class="report-period">Период: ' + F.formatDate(report.from) + " — " + F.formatDate(report.to) + "</div>" +
      '<div class="report-grid">' +
      '<div class="report-panel"><h3>Динамика предзаказов</h3><div class="report-chart">' + chart + "</div>" +
      '<div class="report-chart__axis"><span>' + F.formatDate(report.from) + "</span><span>" + F.formatDate(report.to) + "</span></div></div>" +
      '<div class="report-panel"><h3>По статусам</h3><table class="data-table data-table--compact"><tbody>' + statusRows + "</tbody></table></div>" +
      '<div class="report-panel report-panel--wide"><h3>Топ товаров</h3><table class="data-table data-table--compact">' +
      "<thead><tr><th>#</th><th>Товар</th><th>Кол-во</th><th>Сумма</th></tr></thead><tbody>" + topRows + "</tbody></table></div>" +
      "</div>"
    );

    var fromInput = root.querySelector("[data-report-from]");
    var toInput = root.querySelector("[data-report-to]");
    if (fromInput) fromInput.value = report.from;
    if (toInput) toInput.value = report.to;
  }

  function reportCard(label, value, hint) {
    return '<div class="report-card"><span class="report-card__label">' + label +
      '</span><b class="report-card__value">' + value + "</b>" +
      '<span class="report-card__hint">' + hint + "</span></div>";
  }

  function loadReport(from, to) {
    state.reportLoading = true;
    state.from = from || state.from || defaultFrom();
    state.to = to || state.to || isoDate(new Date());
    setContent('<p class="account-loading">Формируем отчёт…</p>');

    return F.api.report(state.from, state.to)
      .then(function (report) {
        state.report = report;
        state.from = report.from;
        state.to = report.to;
        state.reportLoading = false;
        if (state.tab === "report") renderReport();
      })
      .catch(function (error) {
        state.reportLoading = false;
        if (error.status === 401 || error.status === 403) handleError(error);
        else showPanelError(error.message, "report");
      });
  }

  function downloadReportCsv() {
    var report = state.report;
    if (!report) return;
    var lines = [];
    lines.push("Отчёт по предзаказам ФОРМА");
    lines.push("Период;" + report.from + ";" + report.to);
    lines.push("");
    lines.push("Показатель;Значение");
    lines.push("Предзаказов;" + report.totalPreorders);
    lines.push("Единиц товара;" + report.totalQuantity);
    lines.push("Сумма без отменённых;" + report.totalAmount);
    lines.push("Средний чек;" + report.averageOrderAmount);
    lines.push("Клиентов;" + report.registeredUsers);
    lines.push("Товаров;" + report.productsInCatalog);
    lines.push("");
    lines.push("Статус;Количество");
    Object.keys(report.byStatus).forEach(function (status) {
      lines.push(F.statusLabel(status) + ";" + report.byStatus[status]);
    });
    lines.push("");
    lines.push("Товар;Количество;Сумма");
    report.topProducts.forEach(function (product) {
      lines.push(product.productName + ";" + product.quantity + ";" + product.amount);
    });
    lines.push("");
    lines.push("Дата;Предзаказов");
    report.daily.forEach(function (day) {
      lines.push(day.date + ";" + day.count);
    });

    var blob = new Blob(["\ufeff" + lines.join("\n")], { type: "text/csv;charset=utf-8" });
    var url = URL.createObjectURL(blob);
    var link = document.createElement("a");
    link.href = url;
    link.download = "forma-report-" + report.from + "_" + report.to + ".csv";
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
    F.toast("Отчёт скачан");
  }

  function loadPromoCodes() {
    setContent('<p class="account-loading">Загружаем промокоды…</p>');
    return F.api.adminPromoCodes()
      .then(function (items) {
        state.promocodes = items;
        state.promocodesLoaded = true;
        if (state.tab === "promocodes") renderPromoCodes();
      })
      .catch(function (error) {
        if (error.status === 401 || error.status === 403) handleError(error);
        else showPanelError(error.message, "promocodes");
      });
  }

  function renderPromoCodes() {
    var rows = state.promocodes.map(function (pc) {
      var disc = pc.discountType === "PERCENT"
        ? "−" + Number(pc.discountValue) + "%"
        : "−" + F.formatPrice(pc.discountValue);
      var minAmt = Number(pc.minOrderAmount || 0) > 0 ? "от " + F.formatPrice(pc.minOrderAmount) : "Без минимума";
      var exp = pc.expiresAt ? F.formatDate(pc.expiresAt) : "Бессрочно";
      var statusBadge = pc.active
        ? '<span class="' + F.statusClass("ACTIVE") + '">Активен</span>'
        : '<span class="' + F.statusClass("CANCELLED") + '">Отключён</span>';
      return (
        "<tr>" +
        '<td><strong>' + F.escapeHTML(pc.code) + "</strong></td>" +
        "<td><strong>" + F.escapeHTML(disc) + '</strong><br><span class="table-muted">' + F.escapeHTML(pc.discountTypeLabel) + "</span></td>" +
        "<td>" + F.escapeHTML(minAmt) + "</td>" +
        "<td><strong>" + pc.usedCount + "</strong> / " + pc.maxUses + '<br><span class="table-muted">Осталось: ' + pc.remainingUses + "</span></td>" +
        "<td>" + F.escapeHTML(exp) + "</td>" +
        "<td>" + statusBadge + "</td>" +
        '<td><div class="table-actions">' +
        '<button type="button" class="btn-mini" data-toggle-promo="' + pc.id + '">' + (pc.active ? "Отключить" : "Включить") + "</button>" +
        '<button type="button" class="btn-mini btn-mini--danger" data-delete-promo="' + pc.id + '">Удалить</button>' +
        "</div></td>" +
        "</tr>"
      );
    }).join("");

    setContent(
      '<div class="admin-toolbar">' +
      '<span class="admin-count">Промокодов в SQL: <b>' + state.promocodes.length + "</b></span>" +
      '<button type="button" class="btn-mini" data-add-promo>+ Новый промокод</button>' +
      '<button type="button" class="btn-mini" data-refresh-promos>Обновить</button>' +
      '<a class="btn-mini" href="http://localhost/phpmyadmin/index.php?route=/sql&db=forma_v3&table=v_promo_codes_stats" target="_blank" rel="noopener">Открыть в phpMyAdmin</a>' +
      "</div>" +
      (rows
        ? '<div class="table-wrap"><table class="data-table"><thead><tr>' +
          "<th>Код</th><th>Скидка</th><th>Условие</th><th>Использования</th><th>Действует до</th><th>Статус</th><th>Действия</th>" +
          "</tr></thead><tbody>" + rows + "</tbody></table></div>"
        : '<div class="empty-state"><h3 class="empty-state__title">Промокодов пока нет</h3></div>') +
      '<p class="admin-note">Все промокоды хранятся в SQL-таблице <code>promo_codes</code> (БД <code>forma_v3</code>) и представлении <code>v_promo_codes_stats</code>. Ими можно управлять как из админ-панели, так и напрямую через phpMyAdmin.</p>'
    );
  }

  function buildPromoModal() {
    var modal = document.createElement("div");
    modal.className = "modal";
    modal.setAttribute("role", "dialog");
    modal.setAttribute("aria-modal", "true");
    modal.innerHTML =
      '<div class="modal__box">' +
      '<div class="modal__head">' +
      '<div><div class="modal__title">Новый промокод</div><div class="modal__sub">Сохранится в таблице promo_codes (SQL)</div></div>' +
      '<button type="button" class="modal__close" data-modal-close aria-label="Закрыть"><svg viewBox="0 0 24 24"><path d="M5 5l14 14M19 5L5 19"/></svg></button>' +
      "</div>" +
      '<form id="promo-form" novalidate>' +
      '<div class="field"><label for="pm-code">Код (латиница/цифры)</label><input id="pm-code" required placeholder="SPRING15"></div>' +
      '<div class="form-grid">' +
      '<div class="field"><label for="pm-type">Тип скидки</label><select id="pm-type"><option value="PERCENT">Процент (%)</option><option value="FIXED">Фиксированная (₽)</option></select></div>' +
      '<div class="field"><label for="pm-val">Размер скидки</label><input id="pm-val" type="number" min="1" step="1" value="15" required></div>' +
      "</div>" +
      '<div class="form-grid">' +
      '<div class="field"><label for="pm-min">Мин. сумма заказа (₽)</label><input id="pm-min" type="number" min="0" step="100" value="0"></div>' +
      '<div class="field"><label for="pm-max">Лимит использований</label><input id="pm-max" type="number" min="1" value="50"></div>' +
      "</div>" +
      '<div class="field"><label for="pm-exp">Действует до (необязательно)</label><input id="pm-exp" type="date"></div>' +
      '<button type="submit" class="btn btn--black btn--full">Создать промокод</button>' +
      '<div class="form-status" id="pm-status" hidden></div>' +
      "</form>" +
      "</div>";

    document.body.appendChild(modal);
    document.body.classList.add("is-locked");

    function close() {
      modal.remove();
      document.body.classList.remove("is-locked");
    }

    modal.querySelector("[data-modal-close]").addEventListener("click", close);
    modal.addEventListener("click", function (e) { if (e.target === modal) close(); });

    modal.querySelector("#promo-form").addEventListener("submit", function (e) {
      e.preventDefault();
      var status = modal.querySelector("#pm-status");
      var payload = {
        code: modal.querySelector("#pm-code").value.trim().toUpperCase(),
        discountType: modal.querySelector("#pm-type").value,
        discountValue: Number(modal.querySelector("#pm-val").value),
        minOrderAmount: Number(modal.querySelector("#pm-min").value || 0),
        maxUses: Number(modal.querySelector("#pm-max").value || 50),
        expiresAt: modal.querySelector("#pm-exp").value || null,
        active: true
      };
      F.api.createPromoCode(payload)
        .then(function () {
          close();
          F.toast("Промокод " + payload.code + " создан");
          loadPromoCodes();
        })
        .catch(function (err) {
          status.className = "form-status is-error";
          status.textContent = err.message;
          status.hidden = false;
        });
    });
  }

  root.addEventListener("change", function (event) {
    if (event.target.matches("[data-preorder-filter]")) {
      state.filter = event.target.value;
      renderPreorders();
    }
  });

  root.addEventListener("click", function (event) {
    var tab = event.target.closest("[data-tab]");
    if (tab) {
      showTab(tab.dataset.tab);
      return;
    }

    if (event.target.closest("[data-logout]")) {
      F.clearSession();
      window.location.href = "index.html";
      return;
    }

    if (event.target.closest("[data-refresh-preorders]")) {
      loadPreorders();
      return;
    }

    var retry = event.target.closest("[data-retry-tab]");
    if (retry) {
      showTab(retry.dataset.retryTab);
      return;
    }

    var orderAction = event.target.closest("[data-order-action]");
    if (orderAction) {
      var next = orderAction.dataset.next;
      if (next === "CANCELLED" && !window.confirm("Отменить предзаказ? Действие необратимо.")) return;
      orderAction.disabled = true;
      F.api.updatePreorderStatus(orderAction.dataset.orderAction, next)
        .then(function () {
          F.toast("Статус обновлён");
          state.productsLoaded = false;
          state.usersLoaded = false;
          state.report = null;
          return loadPreorders();
        })
        .catch(function (error) {
          F.toast(error.message);
          orderAction.disabled = false;
        });
      return;
    }

    if (event.target.closest("[data-refresh-products]")) {
      loadProducts();
      return;
    }

    if (event.target.closest("[data-refresh-users]")) {
      loadUsers();
      return;
    }

    if (event.target.closest("[data-refresh-promos]")) {
      loadPromoCodes();
      return;
    }

    if (event.target.closest("[data-add-promo]")) {
      buildPromoModal();
      return;
    }

    var togglePromo = event.target.closest("[data-toggle-promo]");
    if (togglePromo) {
      togglePromo.disabled = true;
      F.api.togglePromoCode(togglePromo.dataset.togglePromo)
        .then(function () {
          F.toast("Статус промокода обновлён");
          loadPromoCodes();
        })
        .catch(function (err) {
          F.toast(err.message);
          togglePromo.disabled = false;
        });
      return;
    }

    var delPromo = event.target.closest("[data-delete-promo]");
    if (delPromo) {
      if (!window.confirm("Удалить этот промокод из базы данных?")) return;
      delPromo.disabled = true;
      F.api.deletePromoCode(delPromo.dataset.deletePromo)
        .then(function () {
          F.toast("Промокод удалён");
          loadPromoCodes();
        })
        .catch(function (err) {
          F.toast(err.message);
          delPromo.disabled = false;
        });
      return;
    }

    if (event.target.closest("[data-add-product]")) {
      buildProductModal(null);
      return;
    }

    var replenish = event.target.closest("[data-replenish-product]");
    if (replenish) {
      var prod = state.products.find(function (item) {
        return String(item.id) === String(replenish.dataset.replenishProduct);
      });
      if (prod) buildReplenishModal(prod);
      return;
    }

    var edit = event.target.closest("[data-edit-product]");
    if (edit) {
      var product = state.products.find(function (item) {
        return String(item.id) === String(edit.dataset.editProduct);
      });
      if (product) buildProductModal(product);
      return;
    }

    var remove = event.target.closest("[data-delete-product]");
    if (remove) {
      var target = state.products.find(function (item) {
        return String(item.id) === String(remove.dataset.deleteProduct);
      });
      if (!target) return;
      if (!window.confirm("Удалить товар «" + target.name + "»? Товар с предзаказами удалить нельзя.")) return;
      remove.disabled = true;
      F.api.deleteProduct(target.id)
        .then(function () {
          F.toast("Товар удалён");
          return loadProducts();
        })
        .catch(function (error) {
          F.toast(error.message);
          remove.disabled = false;
        });
      return;
    }

    if (event.target.closest("[data-report-build]")) {
      var fromInput = root.querySelector("[data-report-from]");
      var toInput = root.querySelector("[data-report-to]");
      if (fromInput.value && toInput.value && fromInput.value > toInput.value) {
        F.toast("Дата начала позже даты окончания");
        return;
      }
      loadReport(fromInput.value, toInput.value);
      return;
    }

    if (event.target.closest("[data-report-csv]")) {
      downloadReportCsv();
    }
  });

  function init() {
    if (!F.isAuthenticated()) {
      redirectToLogin();
      return;
    }

    root.innerHTML = '<p class="account-loading">Проверяем доступ…</p>';

    F.api.me()
      .then(function (data) {
        user = data;
        if (user.role !== "ADMIN") {
          window.location.href = "account.html";
          return null;
        }
        return F.ensureCatalog();
      })
      .then(function (catalog) {
        if (!catalog) return null;
        state.categories = F.CATEGORIES || [];
        renderShell();
        return loadPreorders();
      })
      .catch(function (error) {
        if (error.status === 401) {
          F.clearSession();
          redirectToLogin();
        } else if (error.status === 403) {
          window.location.href = "account.html";
        } else {
          root.innerHTML =
            '<div class="empty-state"><h3 class="empty-state__title">Не удалось открыть админ-панель</h3>' +
            "<p>" + F.escapeHTML(error.message) + "</p>" +
            '<button type="button" class="btn btn--black" data-retry-init>Повторить</button></div>';
          root.querySelector("[data-retry-init]").addEventListener("click", init);
        }
      });
  }

  document.addEventListener("DOMContentLoaded", init);
})();
