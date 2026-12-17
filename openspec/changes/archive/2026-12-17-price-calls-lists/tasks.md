## 1. Steward

- [x] 1.1 `Confirmation.Part(action, Long units, String calls)`, units null: from `Actions.calls(action)` (due, or all with `calls=all`), each call's own cost
- [x] 1.2 `Actions.confirmation` and `Plan` take a part priced by its calls; `/actions/{a}/confirmation` without units does the same
- [x] 1.3 Tests (`CallsPricesTest`, `StewardWebControllerTest`): due vs all, mixed costs, "up to", no list and no units → 400
- [x] 1.4 README (Web API, Actions) and CHANGELOG (0.12)
