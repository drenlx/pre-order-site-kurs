(function () {
  var F = window.FORMA;
  var form = document.getElementById("contact-form");
  if (!form) return;

  var status = document.getElementById("contact-status");

  function setError(name, message) {
    var field = form.querySelector('[data-field="' + name + '"]');
    if (!field) return;
    field.classList.add("has-error");
    var error = field.querySelector(".field__error");
    if (error) error.textContent = message;
  }

  form.addEventListener("submit", function (event) {
    event.preventDefault();
    status.hidden = true;

    form.querySelectorAll(".field, .check-row").forEach(function (field) {
      field.classList.remove("has-error");
      var error = field.querySelector(".field__error");
      if (error) error.textContent = "";
    });

    var name = form.elements.name.value.trim();
    var email = form.elements.email.value.trim();
    var message = form.elements.message.value.trim();
    var consent = form.querySelector("#contact-consent").checked;
    var valid = true;

    if (name.length < 2) {
      setError("name", "Укажите имя");
      valid = false;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      setError("email", "Некорректный email");
      valid = false;
    }
    if (message.length < 10) {
      setError("message", "Опишите вопрос подробнее (минимум 10 символов)");
      valid = false;
    }
    if (!consent) {
      form.querySelector('[data-field="consent"]').classList.add("has-error");
      valid = false;
    }

    if (!valid) {
      status.className = "form-status is-error";
      status.textContent = "Проверьте выделенные поля";
      status.hidden = false;
      return;
    }

    status.className = "form-status is-success";
    status.textContent = "Сообщение отправлено. Ответим на " + email + " в течение рабочего дня.";
    status.hidden = false;
    form.reset();
    F.toast("Спасибо за сообщение");
  });
})();
