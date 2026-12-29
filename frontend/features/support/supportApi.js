import { useEffect, useState } from "react";

export function useResource(api, path, revision = 0) {
  const [state, set] = useState({});
  const [attempt, retry] = useState(0);
  const key = path + "@" + revision + "@" + attempt;
  useEffect(() => {
    const controller = new AbortController();
    const signal = controller.signal;
    api(path, { signal })
      .then((data) => {
        if (!signal.aborted) set({ key, data });
      })
      .catch((error) => {
        if (!signal.aborted) set({ key, error });
      });
    return () => controller.abort();
  }, [api, path, key]);
  return {
    ...(key === state.key ? state : {}),
    refresh: () => retry((n) => n + 1),
  };
}

export function submitAction(api, id, action, value) {
  let body;
  switch (action) {
    case "messages":
    case "notes":
      body = { body: value };
      break;
    case "priority":
      body = { value };
      break;
    case "assign":
      body = { adminId: Number(value) };
      break;
    case "confirm":
      break;
    default:
      body = { reason: value };
  }
  return api("tickets/" + id + "/" + action, {
    method: action === "priority" ? "PATCH" : "POST",
    body,
  });
}
