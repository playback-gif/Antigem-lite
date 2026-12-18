(function () {
  if (window.__agAgent) return "ready";

  function isVisible(el) {
    if (!el) return false;
    const style = window.getComputedStyle(el);
    if (!style || style.display === "none" || style.visibility === "hidden" || parseFloat(style.opacity) === 0) {
      return false;
    }
    const rect = el.getBoundingClientRect();
    return rect.width > 1 && rect.height > 1;
  }

  function cleanText(str, maxLen) {
    return (str || "").replace(/\s+/g, " ").trim().slice(0, maxLen || 80);
  }

  function inspectPage(maxElements) {
    const limit = maxElements || 65;
    document.querySelectorAll("[data-ag-id]").forEach(el => el.removeAttribute("data-ag-id"));

    const selector = [
      "a[href]",
      "button",
      "input",
      "textarea",
      "select",
      "[role='button']",
      "[role='link']",
      "[role='textbox']",
      "[contenteditable='true']"
    ].join(",");

    const nodes = Array.from(document.querySelectorAll(selector));
    const elements = [];
    let idCounter = 1;

    for (const el of nodes) {
      if (elements.length >= limit) break;
      if (!isVisible(el)) continue;

      const tag = el.tagName.toLowerCase();
      const type = (el.getAttribute("type") || "").toLowerCase();
      if (tag === "input" && type === "hidden") continue;

      const id = idCounter++;
      el.setAttribute("data-ag-id", String(id));

      const label = cleanText(
        el.getAttribute("aria-label") ||
        el.getAttribute("placeholder") ||
        el.innerText ||
        el.value ||
        el.getAttribute("title") ||
        el.getAttribute("name") ||
        "",
        70
      );

      elements.push({
        id: id,
        tag: tag,
        type: type || undefined,
        text: label,
        href: tag === "a" ? (el.getAttribute("href") || "").slice(0, 120) : undefined
      });
    }

    const bodyText = cleanText(document.body ? document.body.innerText : "", 2500);

    return JSON.stringify({
      ok: true,
      url: location.href,
      title: document.title || "",
      scrollY: Math.round(window.scrollY || 0),
      scrollHeight: document.documentElement ? document.documentElement.scrollHeight : 0,
      interactiveCount: elements.length,
      elements: elements,
      pageText: bodyText
    });
  }

  function clickById(id) {
    const el = document.querySelector('[data-ag-id="' + id + '"]');
    if (!el) return JSON.stringify({ ok: false, error: "Element id " + id + " not found. Run browser_inspect first." });
    el.scrollIntoView({ behavior: "instant", block: "center" });
    el.focus && el.focus();
    el.click();
    return JSON.stringify({ ok: true, clickedId: id, tag: el.tagName.toLowerCase(), text: cleanText(el.innerText || el.value || "", 60) });
  }

  function typeById(id, text, submit) {
    const el = document.querySelector('[data-ag-id="' + id + '"]');
    if (!el) return JSON.stringify({ ok: false, error: "Element id " + id + " not found. Run browser_inspect first." });
    el.scrollIntoView({ behavior: "instant", block: "center" });
    el.focus && el.focus();

    const tag = el.tagName.toLowerCase();
    if (el.isContentEditable) {
      el.innerText = text;
    } else if (tag === "input" || tag === "textarea") {
      const proto = tag === "textarea" ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      const setter = Object.getOwnPropertyDescriptor(proto, "value")?.set;
      if (setter) setter.call(el, text);
      else el.value = text;
    } else {
      el.textContent = text;
    }

    el.dispatchEvent(new Event("input", { bubbles: true }));
    el.dispatchEvent(new Event("change", { bubbles: true }));

    if (submit) {
      el.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, bubbles: true }));
      el.dispatchEvent(new KeyboardEvent("keyup", { key: "Enter", code: "Enter", keyCode: 13, bubbles: true }));
      if (el.form && typeof el.form.requestSubmit === "function") {
        el.form.requestSubmit();
      } else if (el.form) {
        el.form.submit();
      }
    }

    return JSON.stringify({ ok: true, typedId: id, length: String(text).length, submitted: !!submit });
  }

  function scrollPage(direction) {
    const delta = Math.round(window.innerHeight * 0.75);
    if (direction === "up") window.scrollBy(0, -delta);
    else if (direction === "top") window.scrollTo(0, 0);
    else if (direction === "bottom") window.scrollTo(0, document.documentElement.scrollHeight);
    else window.scrollBy(0, delta);
    return JSON.stringify({ ok: true, scrollY: Math.round(window.scrollY || 0) });
  }

  window.__agAgent = {
    inspect: inspectPage,
    click: clickById,
    type: typeById,
    scroll: scrollPage
  };
  return "installed";
})();
