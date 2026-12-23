window.FORMA = window.FORMA || {};

window.FORMA.PRODUCTS = [
  {
    id: 1,
    name: "Лонгслив Signal",
    category: "top",
    categoryId: 1,
    categoryName: "Верх",
    color: "Белый",
    price: 5990,
    stockLimit: 15,
    status: "ACTIVE",
    image: "assets/products/longsleeve-signal.svg",
    badge: "Новое",
    sizes: [
      { label: "XS", stock: 0 },
      { label: "S", stock: 3 },
      { label: "M", stock: 6 },
      { label: "L", stock: 4 },
      { label: "XL", stock: 2 }
    ],
    description: "Лонгслив из плотного хлопкового джерси. Свободная посадка, спущенное плечо и графика Signal на груди. Создан для предзаказа в рамках первого дропа ФОРМА.",
    composition: "100% хлопок · 240 г/м²",
    care: "Стирка при 30 °C. Не отбеливать. Гладить при низкой температуре. Сушить в расправленном виде."
  },
  {
    id: 2,
    name: "Футболка Grid",
    category: "top",
    categoryId: 1,
    categoryName: "Верх",
    color: "Чёрный",
    price: 3990,
    stockLimit: 20,
    status: "ACTIVE",
    image: "assets/products/tee-grid.svg",
    badge: "Новое",
    sizes: [
      { label: "XS", stock: 4 },
      { label: "S", stock: 0 },
      { label: "M", stock: 8 },
      { label: "L", stock: 5 },
      { label: "XL", stock: 3 }
    ],
    description: "Базовая футболка с графикой Grid. Плотное полотно держит форму, а прямой крой легко сочетается с любыми вещами коллекции.",
    composition: "100% хлопок · 220 г/м²",
    care: "Стирка при 30 °C. Не отбеливать. Гладить при низкой температуре. Сушить в расправленном виде."
  },
  {
    id: 3,
    name: "Худи Static",
    category: "top",
    categoryId: 1,
    categoryName: "Верх",
    color: "Серый меланж",
    price: 7490,
    stockLimit: 14,
    status: "ACTIVE",
    image: "assets/products/hoodie-static.svg",
    badge: "Хит предзаказа",
    sizes: [
      { label: "XS", stock: 2 },
      { label: "S", stock: 4 },
      { label: "M", stock: 5 },
      { label: "L", stock: 3 },
      { label: "XL", stock: 0 }
    ],
    description: "Тяжёлое худи из футера на флисе. Объёмный капюшон, карман-кенгуру и вышивка Static на груди. Тёплый слой для межсезонья.",
    composition: "80% хлопок, 20% полиэстер · 380 г/м²",
    care: "Стирка при 30 °C. Не отбеливать. Гладить при низкой температуре. Сушить в расправленном виде."
  },
  {
    id: 4,
    name: "Куртка Work",
    category: "top",
    categoryId: 1,
    categoryName: "Верх",
    color: "Графит",
    price: 11990,
    stockLimit: 8,
    status: "ACTIVE",
    image: "assets/products/jacket-work.svg",
    badge: "Новое",
    sizes: [
      { label: "S", stock: 2 },
      { label: "M", stock: 3 },
      { label: "L", stock: 2 },
      { label: "XL", stock: 1 }
    ],
    description: "Рабочая куртка с накладными карманами и металлической фурнитурой. Плотный хлопок с эффектом лёгкой потёртости и свободный крой.",
    composition: "100% хлопок · 320 г/м²",
    care: "Стирка при 30 °C. Не отбеливать. Гладить при низкой температуре. Сушить в расправленном виде."
  },
  {
    id: 5,
    name: "Штаны Cargo Form",
    category: "bottom",
    categoryId: 2,
    categoryName: "Низ",
    color: "Серый",
    price: 7990,
    stockLimit: 13,
    status: "ACTIVE",
    image: "assets/products/pants-cargo.svg",
    badge: "",
    sizes: [
      { label: "S", stock: 3 },
      { label: "M", stock: 4 },
      { label: "L", stock: 4 },
      { label: "XL", stock: 2 }
    ],
    description: "Карго-штаны свободного кроя с объёмными накладными карманами. Плотный хлопок, регулируемый пояс и зауженный низ.",
    composition: "100% хлопок · 280 г/м²",
    care: "Стирка при 30 °C. Не отбеливать. Гладить при низкой температуре. Сушить в расправленном виде."
  },
  {
    id: 6,
    name: "Шорты Field",
    category: "bottom",
    categoryId: 2,
    categoryName: "Низ",
    color: "Песочный",
    price: 4490,
    stockLimit: 14,
    status: "ACTIVE",
    image: "assets/products/shorts-field.svg",
    badge: "",
    sizes: [
      { label: "S", stock: 5 },
      { label: "M", stock: 4 },
      { label: "L", stock: 3 },
      { label: "XL", stock: 2 }
    ],
    description: "Широкие шорты из плотного хлопка. Эластичный пояс со стяжкой и боковые карманы — базовая вещь для тёплого сезона.",
    composition: "100% хлопок · 260 г/м²",
    care: "Стирка при 30 °C. Не отбеливать. Гладить при низкой температуре. Сушить в расправленном виде."
  },
  {
    id: 7,
    name: "Кепка Orbit",
    category: "accessory",
    categoryId: 3,
    categoryName: "Аксессуары",
    color: "Чёрный",
    price: 2490,
    stockLimit: 14,
    status: "ACTIVE",
    image: "assets/products/cap-orbit.svg",
    badge: "",
    sizes: [{ label: "ONE SIZE", stock: 14 }],
    description: "Шестипанельная кепка с вышитым логотипом. Регулируемый ремешок с металлической пряжкой.",
    composition: "100% хлопок",
    care: "Ручная стирка при 30 °C. Не отбеливать. Сушить вдали от источников тепла."
  },
  {
    id: 8,
    name: "Сумка Tote Daily",
    category: "accessory",
    categoryId: 3,
    categoryName: "Аксессуары",
    color: "Натуральный",
    price: 2990,
    stockLimit: 10,
    status: "ACTIVE",
    image: "assets/products/tote-daily.svg",
    badge: "Новое",
    sizes: [{ label: "ONE SIZE", stock: 10 }],
    description: "Тоут из плотного хлопкового канваса. Вмещает ноутбук 14″ и всё необходимое на день. Внутренний карман и усиленные ручки.",
    composition: "100% хлопок · канвас 12 oz",
    care: "Ручная стирка при 30 °C. Не отбеливать. Сушить в расправленном виде."
  }
];

window.FORMA.CATEGORY_LABELS = {
  top: "Верх",
  bottom: "Низ",
  accessory: "Аксессуары"
};

window.FORMA.CATEGORY_IDS = {
  top: 1,
  bottom: 2,
  accessory: 3
};

window.FORMA.FREE_SHIPPING_FROM = 13900;
window.FORMA.SHIPPING_COST = 490;
