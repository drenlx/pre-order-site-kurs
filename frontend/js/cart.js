(function () {
  var F = window.FORMA;
  var root = document.getElementById("cart-root");
  var currentItems = [];
  var appliedPromo = null;
  var promoInputValue = "";
  var promoFeedback = null;

  function loadItems() {
    currentItems = F.getCart()
      .map(function (item) {
        var product = F.getProduct(item.id);
        if (!product) return null;
        return {
          product: product,
          size: item.size,
          qty: item.qty
        };
      })
      .filter(Boolean);
  }

  function cartPayload() {
    return currentItems.map(function (item) {
      return { id: item.product.id, size: item.size, qty: item.qty };
    });
  }

  function subtotal() {
    return currentItems.reduce(function (sum, item) {
      return sum + item.product.price * item.qty;
    }, 0);
  }

  function render() {
    loadItems();
    F.updateCartCount();

    if (!currentItems.length) {
      root.innerHTML =
        '<section class="cart-empty">' +
        '<h2 class="cart-empty__title">Пока пусто</h2>' +
        '<p class="cart-empty__text">Выберите вещи из дропа — предзаказ оформляется без оплаты, а оплата происходит при получении.</p>' +
        '<a class="btn btn--black" href="index.html#collection">Перейти в каталог</a>' +
        "</section>";
      document.getElementById("cart-sub").textContent =
        "Добавьте товары в корзину, чтобы оформить предзаказ.";
      return;
    }

    var totalQty = currentItems.reduce(function (sum, item) {
      return sum + item.qty;
    }, 0);
    var amount = subtotal();
    var discountAmount = 0;
    if (appliedPromo) {
      if (amount < Number(appliedPromo.minOrderAmount || 0)) {
        appliedPromo = null;
        promoFeedback = { ok: false, text: "Сумма корзины стала ниже минимальной для промокода" };
      } else if (appliedPromo.discountType === "PERCENT") {
        discountAmount = Math.min(amount, Math.round(amount * Number(appliedPromo.discountValue) / 100));
      } else {
        discountAmount = Math.min(amount, Number(appliedPromo.discountValue || 0));
      }
    }
    var discountedSubtotal = Math.max(0, amount - discountAmount);
    var freeFrom = F.FREE_SHIPPING_FROM || 13900;
    var shippingCost = discountedSubtotal >= freeFrom ? 0 : (F.SHIPPING_COST || 490);
    var total = discountedSubtotal + shippingCost;
    var progress = Math.min(100, Math.round((discountedSubtotal / freeFrom) * 100));
    var progressText = discountedSubtotal >= freeFrom
      ? "Доставка бесплатно"
      : "До бесплатной доставки " + F.formatPrice(freeFrom - discountedSubtotal);

    var items = currentItems
      .map(function (item, index) {
        var product = item.product;
        return (
          '<article class="cart-item">' +
          '<a class="cart-item__pic" href="product.html?id=' + product.id + '">' +
          '<img src="' + F.escapeHTML(product.image) + '" alt="' + F.escapeHTML(product.name) + '">' +
          "</a>" +
          '<div class="cart-item__body">' +
          '<a class="cart-item__name" href="product.html?id=' + product.id + '">' + F.escapeHTML(product.name) + "</a>" +
          '<div class="cart-item__meta">Размер: ' + F.escapeHTML(item.size) + " · " + F.escapeHTML(product.color) + "</div>" +
          '<div class="cart-item__price">' + F.formatPrice(product.price * item.qty) + "</div>" +
          "</div>" +
          '<div class="cart-item__side">' +
          '<div class="qty">' +
          '<button type="button" class="qty__btn" data-cart-minus="' + index + '" aria-label="Уменьшить количество">−</button>' +
          '<span class="qty__value">' + item.qty + "</span>" +
          '<button type="button" class="qty__btn" data-cart-plus="' + index + '" aria-label="Увеличить количество">+</button>' +
          "</div>" +
          '<button type="button" class="remove-btn" data-cart-remove="' + index + '">Удалить</button>' +
          "</div>" +
          "</article>"
        );
      })
      .join("");

    root.innerHTML =
      '<div class="cart-layout">' +
      '<div><div class="cart-list">' + items + "</div></div>" +
      '<aside class="summary">' +
      '<div class="summary__title">Итого</div>' +
      '<div class="summary__row"><span>Товары (' + totalQty + ")</span><b>" + F.formatPrice(amount) + "</b></div>" +
      (appliedPromo && discountAmount > 0
        ? '<div class="summary__row summary__row--discount"><span>Промокод ' + F.escapeHTML(appliedPromo.code) + "</span><b>−" + F.formatPrice(discountAmount) + "</b></div>"
        : "") +
      '<div class="summary__row"><span>Доставка</span><b>' + (shippingCost ? F.formatPrice(shippingCost) : "Бесплатно") + "</b></div>" +
      '<div class="promo-box">' +
      '<label class="promo-box__label" for="promo-input">Промокод</label>' +
      '<div class="promo-row">' +
      '<input id="promo-input" class="promo-input" type="text" placeholder="FORMA10" value="' + F.escapeHTML(appliedPromo ? appliedPromo.code : promoInputValue) + '"' + (appliedPromo ? " disabled" : "") + ">" +
      (appliedPromo
        ? '<button type="button" class="btn btn--outline promo-btn" data-promo-clear>Убрать</button>'
        : '<button type="button" class="btn btn--black promo-btn" data-promo-apply>Применить</button>') +
      "</div>" +
      (promoFeedback
        ? '<div class="promo-msg ' + (promoFeedback.ok ? "is-ok" : "is-error") + '">' + F.escapeHTML(promoFeedback.text) + "</div>"
        : '<div class="promo-hint">Доступные коды: FORMA10, DROP20, WELCOME500</div>') +
      "</div>" +
      '<div class="ship-progress"><div class="ship-progress__text">' + progressText + "</div>" +
      '<div class="ship-progress__bar"><span class="ship-progress__fill" style="width:' + progress + '%"></span></div></div>' +
      '<div class="summary__total"><span>К оплате</span><b>' + F.formatPrice(total) + "</b></div>" +
      '<button type="button" class="btn btn--black btn--full" data-checkout>Оформить предзаказ</button>' +
      '<p class="summary__note">Оплата при получении. Предзаказ можно отменить до подтверждения администратором.</p>' +
      "</aside>" +
      "</div>";

    document.getElementById("cart-sub").textContent =
      "В корзине " + totalQty + " " + F.plural(totalQty, ["единица", "единицы", "единиц"]) + " товара.";
  }

  function persistAndRender() {
    F.saveCart(cartPayload());
    render();
  }

  function changeQuantity(index, delta) {
    var item = currentItems[index];
    if (!item) return;
    var size = item.product.sizes.find(function (option) {
      return option.label === item.size;
    });
    var max = size ? size.stock : 1;
    var next = item.qty + delta;

    if (next < 1) {
      next = 1;
    }
    if (next > max) {
      F.toast("Для размера " + item.size + " доступно " + max + " шт.");
      return;
    }

    item.qty = next;
    persistAndRender();
  }

  function removeItem(index) {
    currentItems.splice(index, 1);
    persistAndRender();
  }

  function openCheckout() {
    if (!F.isAuthenticated()) {
      window.location.href = "login.html?next=" + encodeURIComponent("cart.html");
      return;
    }

    var user = F.getUser() || {};
    var modal = document.createElement("div");
    modal.className = "modal";
    modal.id = "checkout-modal";
    modal.setAttribute("role", "dialog");
    modal.setAttribute("aria-modal", "true");
    modal.setAttribute("aria-label", "Оформление предзаказа");
    modal.innerHTML =
      '<div class="modal__box">' +
      '<div class="modal__head">' +
      '<div><div class="modal__title">Предзаказ</div><div class="modal__sub">Шаг 2 из 2 — подтверждение</div></div>' +
      '<button type="button" class="modal__close" data-checkout-close aria-label="Закрыть">' +
      '<svg viewBox="0 0 24 24"><path d="M5 5l14 14M19 5L5 19"/></svg></button>' +
      "</div>" +
      '<div class="checkout-user"><span class="checkout-user__mark">Ф</span>' +
      "<div><strong>" + F.escapeHTML(user.name || "") + "</strong><br><span>" + F.escapeHTML(user.email || "") + "</span></div></div>" +
      '<form id="checkout-form" novalidate>' +
      '<div class="field"><label for="checkout-comment">Комментарий к предзаказу</label>' +
      '<textarea id="checkout-comment" maxlength="450" placeholder="Например, удобное время звонка или пожелания по доставке"></textarea></div>' +
      '<label class="check-row"><input type="checkbox" id="checkout-consent">' +
      "<span>Согласен с условиями предзаказа и обработкой персональных данных</span></label>" +
      '<button type="submit" class="btn btn--black btn--full">Подтвердить предзаказ</button>' +
      '<div class="form-status" id="checkout-status" hidden></div>' +
      "</form>" +
      "</div>";

    document.body.appendChild(modal);
    document.body.classList.add("is-locked");

    function close() {
      modal.remove();
      document.body.classList.remove("is-locked");
    }

    modal.querySelector("[data-checkout-close]").addEventListener("click", close);
    modal.addEventListener("click", function (event) {
      if (event.target === modal) close();
    });

    var form = modal.querySelector("#checkout-form");
    var status = modal.querySelector("#checkout-status");
    var submit = form.querySelector("button[type=submit]");
    var consent = modal.querySelector("#checkout-consent");

    form.addEventListener("submit", function (event) {
      event.preventDefault();
      if (!consent.checked) {
        status.className = "form-status is-error";
        status.textContent = "Подтвердите согласие с условиями предзаказа.";
        status.hidden = false;
        return;
      }

      status.className = "form-status";
      status.textContent = "Отправляем предзаказ…";
      status.hidden = false;
      submit.disabled = true;

      var comment = modal.querySelector("#checkout-comment").value.trim();
      var created = [];
      var failure = null;
      var queue = currentItems.slice();

      function next() {
        if (!queue.length || failure) {
          finish(created, failure);
          return;
        }
        var item = queue.shift();
        F.api.createPreorder({
          productId: item.product.id,
          quantity: item.qty,
          size: item.size,
          comment: comment,
          promoCode: appliedPromo ? appliedPromo.code : null
        }).then(function (order) {
          created.push({ item: item, order: order });
          next();
        }).catch(function (error) {
          failure = { item: item, error: error };
          next();
        });
      }

      next();

      function finish(createdItems, errorItem) {
        var createdKeys = createdItems.map(function (entry) {
          return String(entry.item.product.id) + "|" + entry.item.size;
        });

        loadItems();
        currentItems = currentItems.filter(function (item) {
          return createdKeys.indexOf(String(item.product.id) + "|" + item.size) === -1;
        });
        F.saveCart(cartPayload());
        if (F.ensureCatalog) {
          F.ensureCatalog(true).catch(function () {});
        }

        close();
        render();

        if (errorItem) {
          showResult(createdItems, errorItem);
        } else {
          showResult(createdItems, null);
        }
      }
    });
  }

  function showResult(created, failure) {
    var modal = document.getElementById("result-modal");
    var box = document.getElementById("result-modal-box");
    var failedText = failure
      ? "<p><strong>Не удалось оформить:</strong> " + F.escapeHTML(failure.item.product.name) +
        " (" + F.escapeHTML(failure.item.size) + "). " + F.escapeHTML(failure.error.message) + "</p>"
      : "";

    var orders = created
      .map(function (entry) {
        return '<span class="order-success__num">Предзаказ № ' + entry.order.id + " · " +
          F.formatPrice(entry.order.totalPrice) + "</span>";
      })
      .join(" ");

    box.innerHTML =
      '<div class="order-success">' +
      '<div class="order-success__icon">✓</div>' +
      "<h3>" + (created.length ? "Предзаказ оформлен" : "Не удалось оформить") + "</h3>" +
      "<p>" + (created.length
        ? "Мы сохранили заявку. Администратор подтвердит её, после чего товар будет готов к выдаче."
        : "Проверьте соединение с сервером и попробуйте ещё раз.") + "</p>" +
      failedText +
      orders +
      '<div class="order-success__actions">' +
      '<a class="btn btn--black" href="account.html">Мои предзаказы</a>' +
      '<button type="button" class="btn btn--outline" data-result-close>Продолжить покупки</button>' +
      "</div>" +
      "</div>";

    modal.hidden = false;
    document.body.classList.add("is-locked");

    function close() {
      modal.hidden = true;
      document.body.classList.remove("is-locked");
    }

    box.querySelector("[data-result-close]").addEventListener("click", close);
    modal.addEventListener("click", function (event) {
      if (event.target === modal) close();
    });
  }

  root.addEventListener("click", function (event) {
    var minus = event.target.closest("[data-cart-minus]");
    if (minus) {
      changeQuantity(Number(minus.dataset.cartMinus), -1);
      return;
    }

    var plus = event.target.closest("[data-cart-plus]");
    if (plus) {
      changeQuantity(Number(plus.dataset.cartPlus), 1);
      return;
    }

    var remove = event.target.closest("[data-cart-remove]");
    if (remove) {
      removeItem(Number(remove.dataset.cartRemove));
      return;
    }

    if (event.target.closest("[data-promo-apply]")) {
      var input = document.getElementById("promo-input");
      var code = input ? input.value.trim().toUpperCase() : "";
      promoInputValue = code;
      if (!code) {
        promoFeedback = { ok: false, text: "Введите код промокода" };
        render();
        return;
      }
      F.api.validatePromoCode(code, subtotal())
        .then(function (res) {
          appliedPromo = res;
          promoFeedback = { ok: true, text: res.message };
          render();
        })
        .catch(function (err) {
          appliedPromo = null;
          promoFeedback = { ok: false, text: err.message };
          render();
        });
      return;
    }

    if (event.target.closest("[data-promo-clear]")) {
      appliedPromo = null;
      promoInputValue = "";
      promoFeedback = null;
      render();
      return;
    }

    if (event.target.closest("[data-checkout]")) {
      openCheckout();
    }
  });

  document.addEventListener("DOMContentLoaded", function () {
    F.ensureCatalog().then(render).catch(render);
  });
})();
