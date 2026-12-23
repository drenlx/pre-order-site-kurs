(function () {
  var F = window.FORMA;
  var root = document.getElementById("account-root");
  var orders = [];
  var user = null;

  function redirectToLogin() {
    window.location.href = "login.html?next=" + encodeURIComponent("account.html");
  }

  function renderProfile() {
    var isAdmin = user.role === "ADMIN";
    var created = user.createdAt ? "С нами с " + F.formatDate(user.createdAt) : "";

    return (
      '<aside class="account-side">' +
      '<div class="profile-card">' +
      '<span class="profile-card__mark">' + F.escapeHTML((user.name || "Ф").charAt(0)) + "</span>" +
      '<h2 class="profile-card__name">' + F.escapeHTML(user.name) + "</h2>" +
      '<p class="profile-card__email">' + F.escapeHTML(user.email) + "</p>" +
      '<span class="' + F.statusClass(isAdmin ? "ADMIN" : "CLIENT") + '">' + F.escapeHTML(user.roleLabel || (isAdmin ? "Администратор" : "Клиент")) + "</span>" +
      (created ? '<p class="profile-card__since">' + F.escapeHTML(created) + "</p>" : "") +
      '<div class="profile-card__actions">' +
      (isAdmin ? '<a class="btn btn--black btn--full" href="admin.html">Панель администратора</a>' : "") +
      '<button type="button" class="btn btn--outline btn--full" data-logout>Выйти</button>' +
      "</div>" +
      "</div>" +
      '<div class="account-hint">' +
      '<span class="account-hint__title">Как это работает</span>' +
      "<p>Новый предзаказ можно отменить самостоятельно. Дальнейшие статусы меняет администратор: подтверждение, готовность к выдаче и завершение.</p>" +
      "</div>" +
      "</aside>"
    );
  }

  function statusSteps(status) {
    var steps = [
      { key: "NEW", label: "Новый" },
      { key: "CONFIRMED", label: "Подтверждён" },
      { key: "READY", label: "Готов" },
      { key: "COMPLETED", label: "Получен" }
    ];
    var currentIndex = steps.findIndex(function (step) {
      return step.key === status;
    });
    var cancelled = status === "CANCELLED";

    return (
      '<div class="order-progress' + (cancelled ? " is-cancelled" : "") + '">' +
      steps.map(function (step, index) {
        return '<span class="order-step' +
          (!cancelled && index <= currentIndex ? " is-done" : "") +
          (!cancelled && index === currentIndex ? " is-current" : "") +
          '">' + step.label + "</span>";
      }).join("") +
      "</div>"
    );
  }

  function orderCard(order) {
    var canCancel = order.status === "NEW";
    var comment = order.comment
      ? '<p class="order-card__comment">' + F.escapeHTML(order.comment) + "</p>"
      : "";
    var promoBadge = order.promoCode
      ? '<div class="promo-tag">Промокод ' + F.escapeHTML(order.promoCode) +
        (order.discountAmount > 0 ? " · −" + F.formatPrice(order.discountAmount) : "") + "</div>"
      : "";

    return (
      '<article class="order-card">' +
      '<header class="order-card__head">' +
      '<div class="order-card__number">Предзаказ № ' + order.id + "</div>" +
      '<span class="' + F.statusClass(order.status) + '">' + F.escapeHTML(order.statusLabel) + "</span>" +
      "</header>" +
      '<div class="order-card__body">' +
      '<a class="order-card__pic" href="product.html?id=' + order.productId + '">' +
      '<img src="' + F.escapeHTML(order.productImage || "assets/favicon.svg") + '" alt="' + F.escapeHTML(order.productName) + '">' +
      "</a>" +
      '<div class="order-card__info">' +
      '<a class="order-card__name" href="product.html?id=' + order.productId + '">' + F.escapeHTML(order.productName) + "</a>" +
      '<div class="order-card__meta">' + order.quantity + " × " + F.formatPrice(order.price) + " · " + F.formatDateTime(order.createdAt) + "</div>" +
      promoBadge +
      comment +
      "</div>" +
      '<div class="order-card__sum"><span>Сумма</span><b>' + F.formatPrice(order.totalPrice) + "</b></div>" +
      "</div>" +
      '<footer class="order-card__foot">' +
      statusSteps(order.status) +
      (canCancel
        ? '<button type="button" class="remove-btn" data-cancel="' + order.id + '">Отменить предзаказ</button>'
        : "") +
      "</footer>" +
      "</article>"
    );
  }

  function renderOrders() {
    if (!orders.length) {
      return (
        '<div class="empty-state">' +
        '<h3 class="empty-state__title">Предзаказов пока нет</h3>' +
        '<p>Выберите вещи из дропа — они появятся здесь сразу после оформления.</p>' +
        '<a class="btn btn--black" href="index.html#collection">Перейти в каталог</a>' +
        "</div>"
      );
    }

    return (
      '<div class="section-head section-head--inner">' +
      "<span>Мои предзаказы <b class=\"orders-count\">" + orders.length + "</b></span>" +
      '<button type="button" class="link-button" data-refresh>Обновить</button>' +
      "</div>" +
      '<div class="orders-list">' + orders.map(orderCard).join("") + "</div>"
    );
  }

  function render() {
    root.innerHTML = renderProfile() + '<div class="account-main">' + renderOrders() + "</div>";
  }

  function loadOrders() {
    return F.api.myPreorders().then(function (data) {
      orders = data;
      render();
    });
  }

  function handleError(error) {
    if (error.status === 401) {
      F.clearSession();
      redirectToLogin();
      return;
    }
    root.innerHTML =
      '<div class="empty-state">' +
      '<h3 class="empty-state__title">Не удалось загрузить кабинет</h3>' +
      "<p>" + F.escapeHTML(error.message) + "</p>" +
      '<button type="button" class="btn btn--black" data-retry>Повторить</button>' +
      "</div>";
  }

  root.addEventListener("click", function (event) {
    if (event.target.closest("[data-logout]")) {
      F.clearSession();
      F.toast("Вы вышли из аккаунта");
      window.location.href = "index.html";
      return;
    }

    if (event.target.closest("[data-refresh]")) {
      loadOrders().catch(function (error) {
        F.toast(error.message);
      });
      return;
    }

    if (event.target.closest("[data-retry]")) {
      init();
      return;
    }

    var cancel = event.target.closest("[data-cancel]");
    if (cancel) {
      if (!window.confirm("Отменить предзаказ? Это действие нельзя отменить.")) return;
      cancel.disabled = true;
      F.api.cancelPreorder(cancel.dataset.cancel)
        .then(function () {
          F.toast("Предзаказ отменён");
          return loadOrders();
        })
        .catch(function (error) {
          F.toast(error.message);
          cancel.disabled = false;
        });
    }
  });

  function init() {
    if (!F.isAuthenticated()) {
      redirectToLogin();
      return;
    }

    root.innerHTML = '<p class="account-loading">Загружаем данные…</p>';

    F.api.me()
      .then(function (data) {
        user = data;
        return loadOrders();
      })
      .catch(handleError);
  }

  document.addEventListener("DOMContentLoaded", init);
})();
