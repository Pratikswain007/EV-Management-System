import React, { createContext, useContext, useRef, useState } from "react";

const OpenTheme = createContext(null);

export function ThemeButton() {
  const open = useContext(OpenTheme);
  return (
    <button
      type="button"
      className="btn theme-trigger"
      aria-haspopup="dialog"
      onClick={open}
    >
      <span className="theme-swatch" />
      Theme color
    </button>
  );
}

function readColor(key) {
  try {
    const color = localStorage.getItem(key);
    return /^#[0-9a-f]{6}$/i.test(color) ? color : null;
  } catch {
    return null;
  }
}

// Use relative luminance to keep text legible even for very light choices.
function palette(color) {
  if (!color) return {};
  const [r, g, b] = color
    .slice(1)
    .match(/../g)
    .map((pair) => {
      const c = parseInt(pair, 16) / 255;
      return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
    });
  const light = 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.18;
  return {
    "--selected": color,
    "--button-text": light ? "black" : "white",
    "--brand": light ? "color-mix(in srgb, var(--selected) 42%, black)" : color,
    "--dark": "color-mix(in srgb, var(--selected) 32%, black)",
    "--accent": "color-mix(in srgb, var(--selected) 35%, white)",
  };
}

export function Theme({ role, children }) {
  const key = "evms-theme-" + role;
  const [color, setColor] = useState(() => readColor(key));
  const [draft, setDraft] = useState("#000000");
  const [error, setError] = useState("");
  const dialog = useRef(null);
  const defaultColor = () =>
    getComputedStyle(dialog.current).getPropertyValue("--default-brand").trim();
  function open() {
    setDraft(color || defaultColor());
    setError("");
    dialog.current.showModal();
  }
  function save(e) {
    e.preventDefault();
    const next = draft === defaultColor() ? null : draft;
    try {
      if (next) localStorage.setItem(key, next);
      else localStorage.removeItem(key);
    } catch {
      setError("Allow site storage in your browser to save this color.");
      return;
    }
    setColor(next);
    dialog.current.close();
  }
  return (
    <div className="app" data-role={role} style={palette(color)}>
      <OpenTheme.Provider value={open}>{children}</OpenTheme.Provider>
      <dialog
        className="theme-dialog"
        ref={dialog}
        aria-labelledby="theme-title"
      >
        <form onSubmit={save}>
          <h2 className="h5 fw-bold" id="theme-title">
            Choose a theme color
          </h2>
          <p>Applies to the {role} portal on this browser.</p>
          <label className="d-flex align-items-center gap-3">
            Color
            <input
              type="color"
              className="form-control form-control-color mt-0"
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
            />
            <span>{draft.toUpperCase()}</span>
          </label>
          <div
            className="rounded-3 border p-3 text-center my-3 fw-bold"
            style={{
              background: draft,
              color: palette(draft)["--button-text"],
            }}
          >
            Button preview
          </div>
          {error && (
            <p role="alert" className="text-danger">
              {error}
            </p>
          )}
          <div className="d-flex flex-wrap gap-2">
            <button
              type="button"
              className="btn btn-link theme-trigger me-auto"
              onClick={() => setDraft(defaultColor())}
            >
              Restore default
            </button>
            <button
              type="button"
              className="btn btn-outline-secondary"
              onClick={() => dialog.current.close()}
            >
              Cancel
            </button>
            <button className="btn btn-success">OK</button>
          </div>
        </form>
      </dialog>
    </div>
  );
}
