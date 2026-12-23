(function () {
  function initHome() {
    var F = window.FORMA;
    var grid = document.getElementById("product-grid");
    if (!grid) return;

    var catChips = Array.prototype.slice.call(document.querySelectorAll("[data-filter]"));
    var sizeChips = Array.prototype.slice.call(document.querySelectorAll("[data-size-filter]"));
    var total = document.querySelector("[data-product-total]");
    var matchedCount = document.querySelector("[data-matched-count]");
    var reset = document.querySelector("[data-reset-filter]");
    var allowedCats = ["all", "top", "bottom", "accessory"];
    var params = new URLSearchParams(window.location.search);
    var initialCat = params.get("category");
    var initialSize = params.get("size");
    var currentCategory = allowedCats.indexOf(initialCat) !== -1 ? initialCat : "all";
    var currentSize = initialSize ? initialSize.toUpperCase() : "ALL";

    function matchesSize(product, sizeFilter) {
      if (sizeFilter === "ALL") return true;
      return (product.sizes || []).some(function (s) {
        return String(s.label).toUpperCase() === sizeFilter && Number(s.stock) > 0;
      });
    }

    function render() {
      var products = (F.PRODUCTS || []).filter(function (product) {
        var catOk = currentCategory === "all" || product.category === currentCategory;
        var sizeOk = matchesSize(product, currentSize);
        return catOk && sizeOk;
      });

      if (total) total.textContent = String((F.PRODUCTS || []).length);
      if (matchedCount) {
        matchedCount.textContent = "Показано: " + products.length + " из " + (F.PRODUCTS || []).length;
      }

      if (!products.length) {
        grid.innerHTML =
          '<div class="empty-state" style="grid-column:1/-1;margin:16px 0">' +
          '<h3 class="empty-state__title">Нет товаров с выбранными параметрами</h3>' +
          "<p>Попробуйте выбрать другой размер или сбросить фильтры.</p>" +
          '<button type="button" class="btn btn--black" data-inline-reset>Сбросить фильтры</button>' +
          "</div>";
        var inlineBtn = grid.querySelector("[data-inline-reset]");
        if (inlineBtn) inlineBtn.addEventListener("click", resetFilters);
      } else {
        grid.innerHTML = products.map(F.productCardHTML).join("");
      }

      catChips.forEach(function (chip) {
        var active = chip.dataset.filter === currentCategory;
        chip.classList.toggle("is-active", active);
        chip.setAttribute("aria-pressed", active ? "true" : "false");
      });

      sizeChips.forEach(function (chip) {
        var active = chip.dataset.sizeFilter.toUpperCase() === currentSize;
        chip.classList.toggle("is-active", active);
        chip.setAttribute("aria-pressed", active ? "true" : "false");
      });
    }

    function updateUrl() {
      var url = new URL(window.location.href);
      if (currentCategory === "all") url.searchParams.delete("category");
      else url.searchParams.set("category", currentCategory);
      if (currentSize === "ALL") url.searchParams.delete("size");
      else url.searchParams.set("size", currentSize);
      url.hash = "collection";
      window.history.replaceState({}, "", url);
    }

    function resetFilters(event) {
      if (event) event.preventDefault();
      currentCategory = "all";
      currentSize = "ALL";
      render();
      window.history.replaceState({}, "", window.location.pathname + "#collection");
    }

    catChips.forEach(function (chip) {
      chip.addEventListener("click", function () {
        currentCategory = chip.dataset.filter;
        render();
        updateUrl();
      });
    });

    sizeChips.forEach(function (chip) {
      chip.addEventListener("click", function () {
        currentSize = chip.dataset.sizeFilter.toUpperCase();
        render();
        updateUrl();
      });
    });

    if (reset) {
      reset.addEventListener("click", resetFilters);
    }

    render();

    window.addEventListener("forma:ready", render);
  }

  document.addEventListener("DOMContentLoaded", initHome);
})();
