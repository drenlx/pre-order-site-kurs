(function () {
  function initCategoryPage() {
    var F = window.FORMA;
    var grid = document.getElementById("category-grid");
    if (!grid) return;

    var categorySlug = grid.dataset.category || "top";
    var sizeChips = Array.prototype.slice.call(document.querySelectorAll("[data-size-filter]"));
    var countNode = document.querySelector("[data-category-count]");
    var currentSize = "ALL";

    function render() {
      var inCategory = (F.PRODUCTS || []).filter(function (product) {
        return product.category === categorySlug;
      });
      var filtered = inCategory.filter(function (product) {
        if (currentSize === "ALL") return true;
        return (product.sizes || []).some(function (s) {
          return String(s.label).toUpperCase() === currentSize && Number(s.stock) > 0;
        });
      });

      if (countNode) {
        countNode.textContent = "Показано: " + filtered.length + " из " + inCategory.length;
      }

      if (!filtered.length) {
        grid.innerHTML =
          '<div class="empty-state" style="grid-column:1/-1;margin:16px 0">' +
          '<h3 class="empty-state__title">Нет вещей этого размера в наличии</h3>' +
          "<p>Выберите другой размер или посмотрите всю категорию.</p>" +
          '<button type="button" class="btn btn--black" data-reset-size>Показать все размеры</button>' +
          "</div>";
        var btn = grid.querySelector("[data-reset-size]");
        if (btn) {
          btn.addEventListener("click", function () {
            currentSize = "ALL";
            render();
          });
        }
      } else {
        grid.innerHTML = filtered.map(F.productCardHTML).join("");
      }

      sizeChips.forEach(function (chip) {
        var active = chip.dataset.sizeFilter.toUpperCase() === currentSize;
        chip.classList.toggle("is-active", active);
        chip.setAttribute("aria-pressed", active ? "true" : "false");
      });
    }

    sizeChips.forEach(function (chip) {
      chip.addEventListener("click", function () {
        currentSize = chip.dataset.sizeFilter.toUpperCase();
        render();
      });
    });

    render();
    window.addEventListener("forma:ready", render);
  }

  document.addEventListener("DOMContentLoaded", initCategoryPage);
})();
