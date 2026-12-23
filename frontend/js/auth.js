(function () {
  var F = window.FORMA;
  var loginForm = document.getElementById("login-form");
  var registerForm = document.getElementById("register-form");
  var form = loginForm || registerForm;
  if (!form) return;

  var isRegister = Boolean(registerForm);
  var status = document.getElementById("auth-status");
  var submit = form.querySelector("button[type=submit]");
  var submitText = submit.textContent;

  function field(name) {
    return form.querySelector('[data-field="' + name + '"]');
  }

  function setError(name, message) {
    var wrapper = field(name);
    if (!wrapper) return;
    wrapper.classList.add("has-error");
    var error = wrapper.querySelector(".field__error");
    if (error) error.textContent = message;
  }

  function clearErrors() {
    form.querySelectorAll(".field, .check-row").forEach(function (wrapper) {
      wrapper.classList.remove("has-error");
      var error = wrapper.querySelector(".field__error");
      if (error) error.textContent = "";
    });
    status.hidden = true;
    status.className = "form-status";
    status.textContent = "";
  }

  function showStatus(message, isError) {
    status.className = "form-status " + (isError ? "is-error" : "is-success");
    status.textContent = message;
    status.hidden = false;
  }

  function isEmail(value) {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
  }

  function validate(values) {
    var valid = true;

    if (isRegister) {
      if (values.name.trim().length < 2) {
        setError("name", "Укажите имя (минимум 2 символа)");
        valid = false;
      }
      if (values.password.length < 8) {
        setError("password", "Пароль должен содержать минимум 8 символов");
        valid = false;
      }
      if (values.password !== values.passwordConfirm) {
        setError("passwordConfirm", "Пароли не совпадают");
        valid = false;
      }
      if (!values.consent) {
        var consent = field("consent");
        if (consent) consent.classList.add("has-error");
        valid = false;
      }
    } else if (!values.password) {
      setError("password", "Введите пароль");
      valid = false;
    }

    if (!values.email.trim()) {
      setError("email", "Укажите email");
      valid = false;
    } else if (!isEmail(values.email.trim())) {
      setError("email", "Некорректный email");
      valid = false;
    }

    return valid;
  }

  function redirectTarget() {
    var user = F.getUser();
    var params = new URLSearchParams(window.location.search);
    var next = params.get("next");
    var allowed = ["account.html", "cart.html", "admin.html"];
    if (next && allowed.indexOf(next) !== -1) {
      if (next === "admin.html" && (!user || user.role !== "ADMIN")) {
        return "account.html";
      }
      return next;
    }
    return user && user.role === "ADMIN" ? "admin.html" : "account.html";
  }

  function applyServerErrors(error) {
    if (error.details) {
      Object.keys(error.details).forEach(function (name) {
        setError(name, error.details[name]);
      });
    }
    showStatus(error.message || "Не удалось выполнить запрос", true);
  }

  form.addEventListener("submit", function (event) {
    event.preventDefault();
    clearErrors();

    var values = {
      name: (form.elements.name && form.elements.name.value) || "",
      email: (form.elements.email && form.elements.email.value) || "",
      password: (form.elements.password && form.elements.password.value) || "",
      passwordConfirm: (form.elements.passwordConfirm && form.elements.passwordConfirm.value) || "",
      consent: Boolean(form.querySelector("#register-consent") && form.querySelector("#register-consent").checked)
    };

    if (!validate(values)) {
      showStatus("Проверьте выделенные поля", true);
      return;
    }

    submit.disabled = true;
    submit.textContent = "Отправляем…";

    var request = isRegister
      ? F.api.register({ name: values.name.trim(), email: values.email.trim(), password: values.password })
      : F.api.login({ email: values.email.trim(), password: values.password });

    request
      .then(function (auth) {
        F.saveSession(auth);
        showStatus(isRegister ? "Аккаунт создан. Переходим в кабинет…" : "Вход выполнен. Переходим…", false);
        F.toast(isRegister ? "Добро пожаловать в ФОРМА" : "Вы вошли в систему");
        setTimeout(function () {
          window.location.href = redirectTarget();
        }, 450);
      })
      .catch(function (error) {
        applyServerErrors(error);
        submit.disabled = false;
        submit.textContent = submitText;
      });
  });

  form.querySelectorAll("input").forEach(function (input) {
    input.addEventListener("input", function () {
      var wrapper = input.closest(".field, .check-row");
      if (wrapper) wrapper.classList.remove("has-error");
    });
  });

  document.querySelectorAll("[data-demo]").forEach(function (button) {
    button.addEventListener("click", function () {
      var demo = button.dataset.demo;
      var credentials = demo === "admin"
        ? { email: "admin@forma.store", password: "admin12345" }
        : { email: "client@forma.store", password: "client12345" };
      form.elements.email.value = credentials.email;
      form.elements.password.value = credentials.password;
      clearErrors();
      if (form.requestSubmit) {
        form.requestSubmit();
      } else {
        form.dispatchEvent(new Event("submit", { cancelable: true }));
      }
    });
  });

  if (F.isAuthenticated() && !new URLSearchParams(window.location.search).get("next")) {
    F.api.me()
      .then(function (user) {
        if (user.role === "ADMIN") {
          window.location.href = "admin.html";
        } else {
          window.location.href = "account.html";
        }
      })
      .catch(function () {
        F.clearSession();
      });
  }
})();
