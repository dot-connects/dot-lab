import { handle } from "./app.js";

export default { async fetch(req, env) { return handle(req, env, env.DB); } };
export { Village } from "./village.js";
