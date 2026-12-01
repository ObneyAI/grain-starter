const context = document.modelContext;
if (typeof context?.registerTool === "function") {
  const ready = import("./webmcp-dialogs.js").then(({ register }) => register(context));
  context.waitForToolsUntil?.(ready);
  await ready;
}
