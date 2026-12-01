import { createAgent, createParts, definePrimitive } from "./ui-sdk-0.1.0-beta.23.js";

const tag = "sk-agent-dialog";
const component = "statekeeper-dialog";
const actions = ["open", "close"];

function ownerOf(button) {
  return button.closest(tag);
}

function modalOf(owner) {
  return owner.querySelector(":scope > sb-modal");
}

const dialog = definePrimitive({
  name: component,
  state: () => ({ open: false, controlId: "" }),
  controlled: ["open", "controlId"],
  agent: { actions: ["setOpen"] },
  api: context => ({
    setOpen(open, controlId) {
      const button = context.element("root");
      const owner = ownerOf(button);
      const modal = modalOf(owner);
      const action = open ? "open" : "close";
      const prompt = owner.getAttribute(`data-sk-${action}`);
      if (owner.id !== controlId || typeof open !== "boolean" || prompt === null || !modal || button.disabled) {
        throw new Error("Action unavailable");
      }
      if (modal.isOpen === open) return;
      if (prompt && !window.confirm(prompt)) throw new Error("Confirmation declined");
      if (open) button.click();
      else modal.close();
    }
  }),
  slots: slot => ({
    root: slot({
      bind(button, { store }) {
        const owner = ownerOf(button);
        const sync = () => store.set({ controlId: owner.id, open: !!modalOf(owner)?.isOpen });
        sync();
        owner.addEventListener("sb-open", sync);
        owner.addEventListener("sb-close", sync);
        return () => {
          owner.removeEventListener("sb-open", sync);
          owner.removeEventListener("sb-close", sync);
        };
      }
    })
  })
});

function visibleControls(agent) {
  return agent.snapshot().filter(row =>
    row.component === component && !row.offPage && row.controlId &&
    document.getElementById(row.controlId)?.localName === tag
  );
}

function describe(row) {
  const owner = document.getElementById(row.controlId);
  return {
    id: row.controlId,
    label: row.label,
    open: row.open,
    actions: row.disabled ? [] : actions.filter(action => owner.hasAttribute(`data-sk-${action}`))
  };
}

function findControl(agent, id) {
  const rows = visibleControls(agent).filter(row => row.controlId === id);
  if (rows.length !== 1) throw new Error("Control unavailable");
  return rows[0];
}

function schema(properties, required) {
  return { type: "object", properties, required, additionalProperties: false };
}

export async function register(context) {
  const agent = createAgent({
    allow: step => step.component === component && step.action === "setOpen" && !step.confirm
  });
  createParts(dialog, {
    root: { tag, display: "contents", target: owner => owner.querySelector(":scope > button") }
  });

  const id = { type: "string", description: "Stable control ID returned by snapshot" };
  const read = { readOnlyHint: true, untrustedContentHint: true };
  const tools = [
    {
      name: "snapshot", description: "List the visible Statekeeper controls enabled for browser agents.",
      inputSchema: schema({}, []), annotations: read,
      execute: () => visibleControls(agent).map(describe)
    },
    {
      name: "query", description: "Read a Statekeeper control and its declared actions.",
      inputSchema: schema({ id }, ["id"]), annotations: read,
      execute: ({ id }) => describe(findControl(agent, id))
    },
    {
      name: "act", description: "Perform one declared action on a Statekeeper control.",
      inputSchema: schema({ id, action: { type: "string", enum: actions } }, ["id", "action"]),
      annotations: { consequentialHint: true, untrustedContentHint: true },
      async execute({ id, action }) {
        const row = findControl(agent, id);
        if (!describe(row).actions.includes(action)) throw new Error("Action unavailable");
        const result = await agent.act({ steps: [{ ref: row.ref, action: "setOpen", args: [action === "open", id] }] });
        if (!result.ok) throw new Error("The dialog action did not complete");
        const current = visibleControls(agent).find(control => control.controlId === id);
        return current ? describe(current) : { id, available: false };
      }
    }
  ];

  const controller = new AbortController();
  try {
    await Promise.all(tools.map(tool => context.registerTool(tool, { signal: controller.signal })));
  } catch (error) {
    controller.abort();
    throw error;
  }
}
