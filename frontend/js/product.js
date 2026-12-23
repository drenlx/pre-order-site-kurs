(function () {
  var F = window.FORMA;

  function getProductId() {
    return new URLSearchParams(window.location.search).get("id");
  }

  function renderMissing() {
    var root = document.getElementById("product-page");
    root.innerHTML =
      '<section class="pdp-missing">' +
      "<h1>Товар не найден</h1>" +
      "<p>Возможно, он больше недоступен или ссылка устарела.</p>" +
      '<a class="btn btn--black" href="index.html#collection">Вернуться в каталог</a>' +
      "</section>";
  }

  function render(product) {
    var root = document.getElementById("product-page");
    var categoryLabel = F.CATEGORY_LABELS[product.category] || product.categoryName || "Каталог";
    var badge = product.badge ? '<span class="pdp__badge">' + F.escapeHTML(product.badge) + "</span>" : "";
    var hasStock = product.sizes.some(function (size) {
      return size.stock > 0;
    });

    var sizes = product.sizes
      .map(function (size) {
        return (
          '<button type="button" class="size-btn" data-size="' +
          F.escapeHTML(size.label) +
          '"' +
          (size.stock <= 0 ? " disabled" : "") +
          ">" +
          '<span>' + F.escapeHTML(size.label) + "</span>" +
          '<small class="size-btn__stock">' + size.stock + " шт.</small>" +
          "</button>"
        );
      })
      .join("");

    var windowText = "";
    if (product.preorderEndDate) {
      windowText = "Приём предзаказов до " + F.formatDate(product.preorderEndDate);
      if (product.arrivalDate) {
        windowText += " · Поступление " + F.formatDate(product.arrivalDate);
      }
    } else if (product.arrivalDate) {
      windowText = "Поступление " + F.formatDate(product.arrivalDate);
    }

    var emptyStockNote = product.status === "COMING_SOON"
      ? "Приём предзаказов скоро откроется"
      : "Лимит предзаказа исчерпан";

    var composition = product.composition
      ? "<li>" + F.escapeHTML(product.composition) + "</li>"
      : "";
    var care = product.care
      ? "<p>" + F.escapeHTML(product.care) + "</p>"
      : "<p>Рекомендации по уходу уточняйте у менеджера.</p>";

    root.innerHTML =
      '<section class="pdp">' +
      '<div class="pdp__media">' +
      badge +
      '<img src="' + F.escapeHTML(product.image) + '" alt="' + F.escapeHTML(product.name) + '">' +
      "</div>" +
      '<div class="pdp__info">' +
      '<span class="pdp__cat">' + F.escapeHTML(categoryLabel) + (product.color ? " · " + F.escapeHTML(product.color) : "") + "</span>" +
      '<h1 class="pdp__title">' + F.escapeHTML(product.name) + "</h1>" +
      '<span class="pdp__price">' + F.formatPrice(product.price) + "</span>" +
      '<p class="pdp__desc">' + F.escapeHTML(product.description) + "</p>" +
      (windowText ? '<p class="pdp__subtle">' + F.escapeHTML(windowText) + "</p>" : "") +
      '<div class="pdp__sizes-block">' +
      '<div class="pdp__label-row"><span class="pdp__label">Размер</span>' +
      '<button type="button" class="link-underline" data-size-table>Таблица размеров</button></div>' +
      '<div class="sizes" data-sizes>' + sizes + "</div>" +
      '<p class="stock-note" data-stock-note>' + (hasStock ? "Выберите размер" : emptyStockNote) + "</p>" +
      "</div>" +
      '<div class="buy-row">' +
      '<div class="qty">' +
      '<button type="button" class="qty__btn" data-qty-minus aria-label="Уменьшить количество">−</button>' +
      '<span class="qty__value" data-qty-value>1</span>' +
      '<button type="button" class="qty__btn" data-qty-plus aria-label="Увеличить количество">+</button>' +
      "</div>" +
      '<button type="button" class="btn btn--black add-btn" data-add' + (hasStock ? "" : " disabled") + ">В предзаказ</button>" +
      "</div>" +
      '<p class="pdp__note">Это предзаказ: оплата при получении. Мы свяжемся с вами после оформления, чтобы подтвердить заявку и доставку.</p>' +
      '<div class="accordions">' +
      "<details class=\"acc\"><summary>Состав и уход</summary><div class=\"acc__body\">" +
      (composition ? "<ul>" + composition + "</ul>" : "") + care +
      "</div></details>" +
      "<details class=\"acc\"><summary>Предзаказ и доставка</summary><div class=\"acc__body\">" +
      "<p>Товары дропа производятся под заказ. После поступления привезём заказ в шоурум на «Флаконе» или отправим СДЭК. Оплата — при получении.</p>" +
      "</div></details>" +
      "<details class=\"acc\"><summary>Возврат</summary><div class=\"acc__body\">" +
      "<p>Предзаказ можно отменить до подтверждения администратором. После получения действуют стандартные правила возврата в течение 14 дней.</p>" +
      "</div></details>" +
      "</div>" +
      "</div>" +
      "</section>";

    var catCrumb = document.getElementById("crumbs-category");
    if (catCrumb) {
      catCrumb.textContent = categoryLabel;
      if (catCrumb.tagName === "A" && F.CATEGORY_PAGES && F.CATEGORY_PAGES[product.category]) {
        catCrumb.href = F.CATEGORY_PAGES[product.category];
      }
    }
    document.getElementById("crumbs-name").textContent = product.name;
    document.title = product.name + " — ФОРМА";

    initProductEvents(product, hasStock);
    renderRelated(product);
  }

  function initProductEvents(product, hasStock) {
    var selectedSize = null;
    var qty = 1;
    var sizeButtons = Array.prototype.slice.call(document.querySelectorAll("[data-size]"));
    var note = document.querySelector("[data-stock-note]");
    var qtyValue = document.querySelector("[data-qty-value]");
    var addButton = document.querySelector("[data-add]");

    function selectSize(button) {
      if (button.disabled) return;
      sizeButtons.forEach(function (item) {
        item.classList.toggle("is-selected", item === button);
      });
      selectedSize = button.dataset.size;
      var size = product.sizes.find(function (option) {
        return option.label === selectedSize;
      });
      qty = 1;
      qtyValue.textContent = "1";
      if (size.stock > 0) {
        var sizeLimit = size.stockLimit != null ? size.stockLimit : size.stock;
        var stockText = "Размер " + size.label + ": доступно " + size.stock + " из " + sizeLimit + " шт.";
        if (size.reservedQuantity > 0) {
          stockText += " (в резерве: " + size.reservedQuantity + " шт.)";
        }
        note.textContent = stockText;
      } else {
        note.textContent = "Размер " + size.label + ": нет в наличии";
      }
    }

    sizeButtons.forEach(function (button) {
      button.addEventListener("click", function () {
        selectSize(button);
      });
    });

    var firstAvailable = sizeButtons.find(function (button) {
      return !button.disabled;
    });
    if (firstAvailable) selectSize(firstAvailable);

    document.querySelector("[data-qty-minus]").addEventListener("click", function () {
      if (qty > 1) {
        qty -= 1;
        qtyValue.textContent = String(qty);
      }
    });

    document.querySelector("[data-qty-plus]").addEventListener("click", function () {
      var size = product.sizes.find(function (option) {
        return option.label === selectedSize;
      });
      var max = size ? size.stock : 1;
      if (qty < max) {
        qty += 1;
        qtyValue.textContent = String(qty);
      } else {
        F.toast("Доступно " + max + " шт.");
      }
    });

    addButton.addEventListener("click", function () {
      if (!selectedSize) {
        F.toast("Выберите размер");
        return;
      }
      var result = F.addToCart(product.id, selectedSize, qty);
      if (result.ok) {
        F.toast(product.name + " · " + selectedSize + " в корзине");
      } else {
        F.toast(result.message);
      }
    });

    document.querySelector("[data-size-table]").addEventListener("click", openSizeTable);
    if (!hasStock) addButton.disabled = true;
  }

  function openSizeTable() {
    var modal = document.createElement("div");
    modal.className = "modal";
    modal.setAttribute("role", "dialog");
    modal.setAttribute("aria-modal", "true");
    modal.setAttribute("aria-label", "Таблица размеров");
    modal.innerHTML =
      '<div class="modal__box">' +
      '<div class="modal__head"><div><div class="modal__title">Таблица размеров</div>' +
      '<div class="modal__sub">Измерения в сантиметрах, допуск ±1 см</div></div>' +
      '<button type="button" class="modal__close" data-close aria-label="Закрыть">' +
      '<svg viewBox="0 0 24 24"><path d="M5 5l14 14M19 5L5 19"/></svg></button></div>' +
      '<table class="size-table"><thead><tr><th>Размер</th><th>Грудь</th><th>Талия</th><th>Бёдра</th></tr></thead>' +
      "<tbody><tr><td>XS</td><td>84–88</td><td>66–70</td><td>90–94</td></tr>" +
      "<tr><td>S</td><td>88–92</td><td>70–74</td><td>94–98</td></tr>" +
      "<tr><td>M</td><td>92–96</td><td>74–78</td><td>98–102</td></tr>" +
      "<tr><td>L</td><td>96–100</td><td>78–84</td><td>102–108</td></tr>" +
      "<tr><td>XL</td><td>100–106</td><td>84–90</td><td>108–114</td></tr>" +
      "<tr><td>ONE SIZE</td><td colspan=\"3\">Универсальный размер</td></tr></tbody></table>" +
      "</div>";
    document.body.appendChild(modal);
    document.body.classList.add("is-locked");

    function close() {
      modal.remove();
      document.body.classList.remove("is-locked");
    }

    modal.querySelector("[data-close]").addEventListener("click", close);
    modal.addEventListener("click", function (event) {
      if (event.target === modal) close();
    });
  }

  function renderRelated(product) {
    var related = F.PRODUCTS.filter(function (item) {
      return item.category === product.category && String(item.id) !== String(product.id);
    }).slice(0, 4);

    if (!related.length) {
      document.getElementById("related").hidden = true;
      return;
    }

    document.getElementById("related").hidden = false;
    document.getElementById("related-grid").innerHTML = related.map(F.productCardHTML).join("");
  }

  function init() {
    var id = getProductId();
    if (!id) {
      renderMissing();
      return;
    }

    F.ensureCatalog()
      .then(function () {
        var product = F.getProduct(id);
        if (!product) {
          renderMissing();
          return;
        }
        render(product);
      })
      .catch(renderMissing);
  }

  document.addEventListener("DOMContentLoaded", init);
})();
