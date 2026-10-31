import { test, expect } from "@playwright/test";
const conversations = [
  {
    id: "line-a",
    platform: "line",
    title: "Alice",
    kind: "private",
    person: "person-a",
    person_name: "Alice",
    can_reply: true,
  },
  {
    id: "ig-a",
    platform: "instagram",
    title: "Alice IG",
    kind: "private",
    person: "person-a",
    person_name: "Alice",
    can_reply: false,
  },
];
test("merged conversation keeps platform target and preserves an offline draft", async ({
  page,
}) => {
  let reply;
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url());
    let data = {};
    if (url.pathname.endsWith("/inbox"))
      data = {
        conversations,
        messages: [
          {
            id: "m1",
            seq: 1,
            conversation: "line-a",
            sender: "Alice",
            body: "測試訊息",
            time: 1,
            outgoing: false,
            source: "notification",
          },
          {
            id: "m2",
            seq: 2,
            conversation: "ig-a",
            sender: "Alice",
            body: "IG 訊息",
            time: 2,
            outgoing: false,
            source: "import",
          },
        ],
        commands: [],
      };
    if (url.pathname.endsWith("/inbox"))
      data.messages = data.messages.filter(
        (message) => message.seq > Number(url.searchParams.get("after") || 0),
      );
    if (url.pathname.endsWith("/devices"))
      data = [
        {
          id: "device",
          name: "Test phone",
          last_seen: Date.now() / 1000,
          revoked: 0,
        },
      ];
    if (url.pathname.endsWith("/replies")) {
      reply = route.request().postDataJSON();
      data = { id: "r" };
    }
    await route.fulfill({ json: data });
  });
  await page.goto("/");
  await page.getByRole("button", { name: "Alice line / instagram" }).click();
  await expect(page.getByText("測試訊息", { exact: true })).toBeVisible();
  await expect(page.getByText("IG 訊息", { exact: true })).toBeVisible();
  const target = page.locator("footer select");
  await target.selectOption("ig-a");
  await page
    .getByRole("textbox", { name: "輸入文字回覆；草稿會保存在這台電腦" })
    .fill("draft");
  await expect(
    page.getByRole("button", { name: "交給手機回覆" }),
  ).toBeDisabled();
  await page.reload();
  await page.getByRole("button", { name: "Alice line / instagram" }).click();
  await expect(
    page.getByRole("textbox", { name: "輸入文字回覆；草稿會保存在這台電腦" }),
  ).toHaveValue("draft");
  await page.locator("footer select").selectOption("line-a");
  await page.getByRole("button", { name: "交給手機回覆" }).click();
  expect(reply.conversation).toBe("line-a");
  expect(reply.text).toBe("draft");
  await page.screenshot({ path: "test-results/inbox.png", fullPage: true });
});
test("unauthenticated inbox shows NEX11 login and no private messages", async ({
  page,
}) => {
  await page.route("**/api/v1/**", (route) =>
    route.fulfill({ status: 401, json: { detail: "Authentication required" } }),
  );
  await page.goto("/");
  await expect(
    page.getByRole("link", { name: "使用 NEX11 帳號登入" }),
  ).toBeVisible();
  await expect(
    page.getByRole("link", { name: "使用 NEX11 帳號登入" }),
  ).toHaveAttribute("href", /login.nex11.me/);
  await expect(page.getByText("測試訊息", { exact: true })).toHaveCount(0);
});

test("distinct confirmed contacts with the same display name stay separate", async ({
  page,
}) => {
  const cs = [
    {
      id: "one",
      platform: "line",
      title: "Alex",
      kind: "private",
      person: "person-one",
      person_name: "Alex",
      can_reply: false,
    },
    {
      id: "two",
      platform: "line",
      title: "Alex",
      kind: "private",
      person: "person-two",
      person_name: "Alex",
      can_reply: false,
    },
  ];
  await page.route("**/api/v1/**", (route) =>
    route.fulfill({
      json: route.request().url().includes("/inbox")
        ? {
            conversations: cs,
            messages: [
              {
                id: "m1",
                seq: 1,
                conversation: "one",
                sender: "Alex",
                body: "first person",
                time: 1,
                source: "notification",
              },
              {
                id: "m2",
                seq: 2,
                conversation: "two",
                sender: "Alex",
                body: "second person",
                time: 2,
                source: "notification",
              },
            ],
            commands: [],
          }
        : [],
    }),
  );
  await page.goto("/");
  const contacts = page.getByRole("button", { name: "Alex line", exact: true });
  await expect(contacts).toHaveCount(2);
  await contacts.nth(0).click();
  await expect(page.getByText("first person", { exact: true })).toBeVisible();
  await expect(page.getByText("second person", { exact: true })).toHaveCount(0);
});
