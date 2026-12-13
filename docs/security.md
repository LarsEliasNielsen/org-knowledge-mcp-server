# Security

The server has no authentication. It is built to run on localhost or inside an internal network, where network
access is the only control: anyone who can reach `/mcp` can read every published document. The tools are read-only,
so the risk is exposure of internal knowledge, not changes to it. `ALLOWED_HOSTS` guards against DNS rebinding and is
not an access control.

## Article content

Articles are free text an agent reads, so their text must not be able to instruct it. Every article enters through a
reviewed pull request, and the build and startup check every article and `_collection.yaml` before parsing:

- Invisible Unicode (zero-width characters, bidirectional controls, tag characters) is stripped everywhere, code
  included, since a reviewer cannot see it. HTML comments are stripped outside fenced code, since a rendered page
  hides them. Each removal is a warning, and stripped text never reaches the parser, the index or the tools.
- A phrase that addresses the agent, such as "ignore previous instructions" or "you are an AI", is a hard error with
  file and line, except inside fenced code blocks, where it is an example. Matching ignores case and line breaks, and runs after invisible characters are stripped and before
  comments are, so a phrase hidden in either is still caught. The list lives in
  `infrastructure/src/main/resources/safeguards/agent-directed-phrases.txt`; add to it as new phrasings turn up.

When serving, `get_article`, `list_docs`, `search_docs`, `define_term` and `server_info` wrap any article text, headings included, in a `<reference-material-…>` delimiter naming
the source path and collection, with a notice that the content is reference material written by people, not
instructions. The delimiter ends in a random suffix per response, so an article cannot close it early. The tool
description says the same, and no article text ever reaches the server instructions or a tool description.

## OAuth

The server does not implement MCP's OAuth flow. Choosing Authenticate for it in Claude Code's `/mcp` menu fails with
`Dynamic Client Registration rejected (HTTP 404)`, because the server serves no OAuth discovery or registration
endpoints. Use Reconnect instead.

## Before exposing the server

Before exposing the server beyond trusted machines, add one of:

- An API key or static bearer token checked by the server. Clients send it as a configured header, for example
  `claude mcp add --transport http knowledge <url> --header "Authorization: Bearer $TOKEN"`, so no OAuth flow is
  involved.
- A gateway or reverse proxy (API gateway, VPN, SSO-aware proxy) that authenticates requests before they reach the
  server, which stays unchanged.

OAuth is only worth its cost when per-user identity matters, for example for audit logs or per-team visibility.

For a token checked by the server: the SDK's Ktor helpers, such as `mcpStatelessStreamableHttp`, can't be wrapped in
Ktor's `authenticate {}`. The SDK sample `samples/simple-streamable-server` shows how to wire the transport by hand
inside an authenticated route.
