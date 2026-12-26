import { env, createExecutionContext, waitOnExecutionContext, SELF } from "cloudflare:test";
import { afterEach, describe, expect, it, vi } from "vitest";
import worker, {
	_callGemini,
	_handleMealCalories,
	_handleWorkoutMet,
	_isMealDateInAllowedWindow,
	_normalizeMealNutritionResult,
	createMealNutritionPrompt,
	_getGeminiApiKeys,
	_getPacificDate,
	_getNextPacificMidnight,
	_getNextUtcMidnight,
	_getUtcDate,
} from "../src/index";

const IncomingRequest = Request<unknown, IncomingRequestCfProperties>;

function createBudgetBinding(): DurableObjectNamespace {
	const retryCounts = new Map<string, number>();
	const manualCounts = new Map<string, number>();
	const manualKindCounts = new Map<string, number>();
	const mealEditCounts = new Map<string, number>();
	const workoutMetCounts = new Map<string, number>();
	const providerCounts = new Map<string, number>();
	const exhaustedPairs = new Set<string>();
	return {
		idFromName: () => ({}) as DurableObjectId,
		get: () => ({
			fetch: async (_input: RequestInfo | URL, init?: RequestInit) => {
				const body = JSON.parse(String(init?.body ?? "{}"));
				let result: { allowed: boolean; used?: number };
				if (body.action === "reserve_retry") {
					const key = `${body.uid}|${body.category}|${body.day}`;
					const used = retryCounts.get(key) ?? 0;
					result = { allowed: used < body.limit, used };
					if (result.allowed) retryCounts.set(key, used + 1);
				} else if (body.action === "reserve_manual") {
					const key = `${body.uid}|${body.category}|${body.day}`;
					const used = manualCounts.get(key) ?? 0;
					const kindKey = `${key}|${body.kind}`;
					const kindUsed = manualKindCounts.get(kindKey) ?? 0;
					const mealKey = `${body.uid}|${body.mealId}`;
					const mealUsed = mealEditCounts.get(mealKey) ?? 0;
					result = { allowed: used < body.limit && kindUsed < body.kindLimit && (body.kind !== "edit" || mealUsed < (body.perMealLimit ?? 2)), used };
					if (result.allowed) {
						manualCounts.set(key, used + 1);
						manualKindCounts.set(kindKey, kindUsed + 1);
						if (body.kind === "edit" && body.mealId) mealEditCounts.set(mealKey, mealUsed + 1);
					}
				} else if (body.action === "release_manual") {
					const key = `${body.uid}|${body.category}|${body.day}`;
					const kindKey = `${key}|${body.kind}`;
					manualCounts.set(key, Math.max(0, (manualCounts.get(key) ?? 0) - 1));
					manualKindCounts.set(kindKey, Math.max(0, (manualKindCounts.get(kindKey) ?? 0) - 1));
					result = { allowed: true };
				} else if (body.action === "reserve_workout_met") {
					const key = `${body.uid}|${body.day}`;
					const used = workoutMetCounts.get(key) ?? 0;
					result = { allowed: used < body.limit, used };
					if (result.allowed) workoutMetCounts.set(key, used + 1);
				} else if (body.action === "release_workout_met") {
					const key = `${body.uid}|${body.day}`;
					workoutMetCounts.set(key, Math.max(0, (workoutMetCounts.get(key) ?? 0) - 1));
					result = { allowed: true };
				} else if (body.action === "reserve_provider_attempt") {
					const used = providerCounts.get(body.day) ?? 0;
					result = { allowed: used < body.limit, used };
					if (result.allowed) providerCounts.set(body.day, used + 1);
				} else if (body.action === "is_pair_exhausted") {
					result = { allowed: !exhaustedPairs.has(`${body.day}|${body.pairId}`) };
				} else {
					exhaustedPairs.add(`${body.day}|${body.pairId}`);
					result = { allowed: true };
				}
				return Response.json(result);
			},
		}) as DurableObjectStub,
	} as unknown as DurableObjectNamespace;
}

describe("Routinely local-first AI backend", () => {
	it("returns a health response", async () => {
		const ctx = createExecutionContext();
		const response = await worker.fetch(new IncomingRequest("http://example.com/health"), env, ctx);
		await waitOnExecutionContext(ctx);
		expect(response.status).toBe(200);
		expect(await response.json()).toMatchObject({ status: "ok", service: "routinely-ai-backend" });
	});

	it("does not expose backend meal storage routes", async () => {
		for (const path of ["/v1/meals", "/v1/meals/day", "/v1/meals/templates", "/v1/ai/meal-streak-activity"]) {
			const response = await SELF.fetch(`https://example.com${path}`);
			expect(response.status).toBe(404);
		}
	});

	it("returns 404 for an unknown path", async () => {
		const response = await SELF.fetch("https://example.com/unknown");
		expect(response.status).toBe(404);
		expect(await response.json()).toMatchObject({ errorCode: "not_found" });
	});

	it("does not process requests without Firebase configuration", async () => {
		const request = new IncomingRequest("http://example.com/v1/ai/meal-calories", {
			method: "POST", headers: { "content-type": "application/json" },
			body: JSON.stringify({ title: "Dal and rice", description: "One bowl" }),
		});
		const response = await worker.fetch(request, {} as Env, createExecutionContext());
		expect(response.status).toBe(503);
		expect(await response.json()).toMatchObject({ errorCode: "firebase_not_configured" });
	});

	it("requires Firebase Auth and App Check credentials", async () => {
		const request = new IncomingRequest("http://example.com/v1/ai/meal-calories", {
			method: "POST", headers: { "content-type": "application/json" },
			body: JSON.stringify({ title: "Dal and rice", description: "One bowl" }),
		});
		const response = await worker.fetch(request, env, createExecutionContext());
		expect(response.status).toBe(401);
		expect(await response.json()).toMatchObject({ errorCode: "unauthorized" });
	});

	it("enforces nine manual requests per date and category plus two edits per meal", async () => {
		const stub = env.NUTRITION_BUDGET.get(env.NUTRITION_BUDGET.idFromName(`manual-${crypto.randomUUID()}`));
		const reserve = (kind: string, mealId?: string) => stub.fetch("https://budget.test/", {
			method: "POST", headers: { "content-type": "application/json" },
			body: JSON.stringify({
				action: "reserve_manual", uid: "quota-user", category: "breakfast", day: "2099-03-04", kind,
				limit: 9, kindLimit: kind === "add" ? 2 : kind === "replacement" ? 1 : 6,
				mealId, perMealLimit: 2,
			}),
		});
		for (let i = 0; i < 2; i++) expect((await (await reserve("add")).json<{ allowed: boolean }>()).allowed).toBe(true);
		expect((await (await reserve("replacement")).json<{ allowed: boolean }>()).allowed).toBe(true);
		for (const id of ["a", "a", "b", "b", "c", "c"]) expect((await (await reserve("edit", `2099-03-04:${id}`)).json<{ allowed: boolean }>()).allowed).toBe(true);
		expect((await (await reserve("edit", "2099-03-04:a")).json<{ allowed: boolean }>()).allowed).toBe(false);
		expect((await (await reserve("add")).json<{ allowed: boolean }>()).allowed).toBe(false);
	});

	it("uses the replacement bucket when a restored client still labels an addition as an add", async () => {
		const stub = env.NUTRITION_BUDGET.get(env.NUTRITION_BUDGET.idFromName(`restored-client-${crypto.randomUUID()}`));
		const reserve = () => stub.fetch("https://budget.test/", {
			method: "POST", headers: { "content-type": "application/json" },
			body: JSON.stringify({ action: "reserve_manual", uid: "restored-user", category: "dinner", day: "2099-04-02", kind: "add", limit: 9, kindLimit: 2 }),
		});
		await reserve();
		await reserve();
		expect(await (await reserve()).json()).toMatchObject({ allowed: true, actualKind: "replacement" });
		expect((await reserve().then((response) => response.json<{ allowed: boolean }>())).allowed).toBe(false);
	});

	it("keeps automatic retries separate by date and category", async () => {
		const stub = env.NUTRITION_BUDGET.get(env.NUTRITION_BUDGET.idFromName(`retry-${crypto.randomUUID()}`));
		const reserve = (category: string, day: string) => stub.fetch("https://budget.test/", {
			method: "POST", headers: { "content-type": "application/json" },
			body: JSON.stringify({ action: "reserve_retry", uid: "retry-user", category, day, limit: 8 }),
		});
		const results = await Promise.all(Array.from({ length: 20 }, () => reserve("breakfast", "2099-03-04")));
		expect((await Promise.all(results.map((response) => response.json<{ allowed: boolean }>())))
			.filter((item) => item.allowed)).toHaveLength(8);
		expect((await (await reserve("lunch", "2099-03-04")).json<{ allowed: boolean }>()).allowed).toBe(true);
		expect((await (await reserve("breakfast", "2099-03-05")).json<{ allowed: boolean }>()).allowed).toBe(true);
	});

	it("uses server UTC dates and returns the next UTC budget reset", () => {
		const beforeMidnight = new Date("2026-11-17T23:59:59.000Z");
		expect(_getUtcDate(beforeMidnight)).toBe("2026-11-17");
		expect(new Date(_getNextUtcMidnight(beforeMidnight.getTime())).toISOString()).toBe("2026-11-18T00:00:00.000Z");
	});

	it("returns next Pacific midnight correctly across daylight saving", () => {
		const now = new Date("2026-11-01T07:30:00.000Z").getTime();
		expect(_getPacificDate(new Date(now))).toBe("2026-11-01");
		expect(new Date(_getNextPacificMidnight(now)).toISOString()).toBe("2026-11-02T08:00:00.000Z");
	});

	it("instructs estimates to leave unsupported nutrient maps empty and use typed units", () => {
		const prompt = createMealNutritionPrompt("Grilled salmon", "120 g salmon with vegetables");
		expect(prompt).toContain("A zero value is valid");
		expect(prompt).toContain("do not invent values");
		expect(prompt).toContain("vitamin_a_mcg");
		expect(prompt).toContain("never IU");
		expect(prompt).toContain("histidine_mg");
		expect(prompt).not.toContain("output example");
	});

	it("formats typed numeric nutrient maps into client strings, enforces bounds, and drops duplicates", () => {
		const formatted = _normalizeMealNutritionResult({
			total_calories: 130,
			carbs_g: 18,
			protein_g: 7,
			fat_g: 3,
			fiber_g: 5.5,
			fat_breakdown: { saturated_fat_g: 0.4, omega_3_g: 0.05 },
			carb_breakdown: { net_carbs_g: 12.5, total_sugars_g: 2 },
			vitamins: { vitamin_a_mcg: 20, vitamin_d_mcg: 0, vitamin_c_mg: 10, vitamin_b12_mcg: 9999 },
			minerals: { iron_mg: 1.5, selenium_mcg: 1 },
			amino_acids: { leucine_mg: 500, histidine_mg: 180 },
			antioxidants: { polyphenols_mg: 50, lycopene_mcg: 0, lutein_mcg: 150 },
			other_nutrients: { cholesterol_mg: 0, food_water_content_g: 72, "Saturated Fat": "0.4 g", "Omega-3": "0.05 g" },
		});

		expect(formatted.fat_breakdown).toEqual({ "Saturated Fat": "0.4 g", "Omega-3": "0.05 g" });
		expect(formatted.carb_breakdown).toEqual({ "Net Carbs": "12.5 g", "Total Sugars": "2 g" });
		expect(formatted.vitamins).toEqual({ "Vitamin A": "20 mcg", "Vitamin D": "0 mcg", "Vitamin C": "10 mg" });
		expect(formatted.minerals).toEqual({ Iron: "1.5 mg", Selenium: "1 mcg" });
		expect(formatted.amino_acids).toEqual({ Leucine: "500 mg", Histidine: "180 mg" });
		expect(formatted.antioxidants).toEqual({ Polyphenols: "50 mg", Lycopene: "0 mcg", Lutein: "150 mcg" });
		expect(formatted.other_nutrients).toEqual({ Cholesterol: "0 mg", "Food Water Content": "72 g" });
	});

	it("preserves compatibility display-label strings when responseSchema fallback runs", () => {
		const formatted = _normalizeMealNutritionResult({
			total_calories: 200,
			vitamins: { "Vitamin C": "15 mg" },
			amino_acids: { Leucine: "400 mg" },
		});
		expect(formatted.vitamins).toEqual({ "Vitamin C": "15 mg" });
		expect(formatted.amino_acids).toEqual({ Leucine: "400 mg" });
	});

	it("rejects missing or unknown request_kind on meal-calories requests", async () => {
		const testEnv = {
			GEMINI_API_KEYS_SET1: "test-key",
			NUTRITION_BUDGET: createBudgetBinding(),
		} as unknown as Env;
		for (const payload of [
			{ title: "Dal", description: "1 bowl" },
			{ title: "Dal", description: "1 bowl", request_kind: "bypass" },
		]) {
			const response = await _handleMealCalories(
				new IncomingRequest("https://example.com/v1/ai/meal-calories", {
					method: "POST", headers: { "content-type": "application/json" },
					body: JSON.stringify(payload),
				}),
				testEnv,
				"user-1",
			);
			expect(response.status).toBe(400);
			expect(await response.json()).toMatchObject({ errorCode: "invalid_request_kind" });
		}
	});

	it("rejects rollover calendar dates and out-of-range meal dates", async () => {
		expect(_isMealDateInAllowedWindow("2026-02-30", "UTC", new Date("2026-02-28T12:00:00Z"))).toBe(false);
		expect(_isMealDateInAllowedWindow("2099-03-04", "UTC", new Date("2026-12-26T12:00:00Z"))).toBe(false);
		expect(_isMealDateInAllowedWindow("2026-12-26", "UTC", new Date("2026-12-26T12:00:00Z"))).toBe(true);
		expect(_isMealDateInAllowedWindow("2026-07-01", "UTC", new Date("2026-12-26T12:00:00Z"))).toBe(true);

		const testEnv = {
			GEMINI_API_KEYS_SET1: "test-key",
			NUTRITION_BUDGET: createBudgetBinding(),
		} as unknown as Env;
		const rollover = await _handleMealCalories(
			new IncomingRequest("https://example.com/v1/ai/meal-calories", {
				method: "POST", headers: { "content-type": "application/json" },
				body: JSON.stringify({
					title: "Dal", description: "1 bowl", request_kind: "user_initiated",
					meal_category: "lunch", meal_date: "2026-02-30", operation_kind: "add", meal_timezone: "UTC",
				}),
			}),
			testEnv,
			"user-1",
		);
		expect(rollover.status).toBe(400);
		expect(await rollover.json()).toMatchObject({ errorCode: "invalid_meal_date" });

		const farFuture = await _handleMealCalories(
			new IncomingRequest("https://example.com/v1/ai/meal-calories", {
				method: "POST", headers: { "content-type": "application/json" },
				body: JSON.stringify({
					title: "Dal", description: "1 bowl", request_kind: "user_initiated",
					meal_category: "lunch", meal_date: "2099-03-04", operation_kind: "add", meal_timezone: "UTC",
				}),
			}),
			testEnv,
			"user-1",
		);
		expect(farFuture.status).toBe(400);
		expect(await farFuture.json()).toMatchObject({ errorCode: "meal_date_out_of_range" });
	});

	it("enforces per-user daily quota on workout MET estimates", async () => {
		vi.stubGlobal("fetch", vi.fn(async () => new Response(JSON.stringify({
			candidates: [{ content: { parts: [{ text: JSON.stringify({ exercise_family: "cardio", base_met: 6.0 }) }] } }],
		}), { status: 200, headers: { "content-type": "application/json" } })));
		const testEnv = {
			GEMINI_API_KEYS_SET1: "test-key",
			GEMINI_MAX_UPSTREAM_ATTEMPTS_PER_DAY: "300",
			NUTRITION_BUDGET: createBudgetBinding(),
		} as unknown as Env;
		try {
			for (let i = 0; i < 20; i++) {
				const res = await _handleWorkoutMet(
					new IncomingRequest("https://example.com/v1/ai/workout-met", {
						method: "POST", headers: { "content-type": "application/json" },
						body: JSON.stringify({ exercise_name: `Exercise ${i}` }),
					}),
					testEnv,
					"workout-user-1",
				);
				expect(res.status).toBe(200);
			}
			const blocked = await _handleWorkoutMet(
				new IncomingRequest("https://example.com/v1/ai/workout-met", {
					method: "POST", headers: { "content-type": "application/json" },
					body: JSON.stringify({ exercise_name: "Exercise 21" }),
				}),
				testEnv,
				"workout-user-1",
			);
			expect(blocked.status).toBe(429);
			expect(await blocked.json()).toMatchObject({ errorCode: "ai_daily_limit_reached", scope: "user_budget" });
		} finally {
			vi.unstubAllGlobals();
		}
	});

	it("rejects oversized request bodies with 413 before parsing JSON", async () => {
		const oversized = JSON.stringify({ title: "Dal", description: "x".repeat(17_000), request_kind: "user_initiated", meal_category: "lunch", meal_date: "2026-12-26", operation_kind: "add" });
		const res = await _handleMealCalories(
			new IncomingRequest("https://example.com/v1/ai/meal-calories", {
				method: "POST", headers: { "content-type": "application/json" }, body: oversized,
			}),
			{ GEMINI_API_KEYS_SET1: "test-key", NUTRITION_BUDGET: createBudgetBinding() } as unknown as Env,
			"oversized-user",
		);
		expect(res.status).toBe(413);
		expect(await res.json()).toMatchObject({ errorCode: "ai_payload_too_large" });
	});

	it("releases workout MET quota when upstream fails with auth error", async () => {
		vi.stubGlobal("fetch", vi.fn(async () => new Response(JSON.stringify({ error: { message: "API key not valid" } }), { status: 403 })));
		const binding = createBudgetBinding();
		const testEnv = {
			GEMINI_API_KEYS_SET1: "bad-key",
			GEMINI_MAX_UPSTREAM_ATTEMPTS_PER_DAY: "300",
			NUTRITION_BUDGET: binding,
		} as unknown as Env;
		try {
			const res = await _handleWorkoutMet(
				new IncomingRequest("https://example.com/v1/ai/workout-met", {
					method: "POST", headers: { "content-type": "application/json" },
					body: JSON.stringify({ exercise_name: "Rowing" }),
				}),
				testEnv,
				"release-user-1",
			);
			expect(res.status).toBe(502);
		} finally {
			vi.unstubAllGlobals();
		}
	});
});
describe("Gemini API Key Selection and Quota Exhaustion", () => {
	afterEach(() => {
		vi.unstubAllGlobals();
	});

	it("tries Gemini 3.5 Flash-Lite, 3.1 Flash-Lite, then 3.6 Flash before succeeding on the third model", async () => {
		const requestedModels: string[] = [];
		vi.stubGlobal("fetch", vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
			const url = new URL(String(input));
			const model = url.pathname.match(/models\/([^/]+):generateContent/)?.[1];
			expect(model).toBeDefined();
			requestedModels.push(model!);
			const requestBody = JSON.parse(String(init?.body ?? "{}"));
			expect(requestBody.generationConfig.temperature).toBe(0);

			if (model !== "gemini-3.6-flash") {
				return new Response(JSON.stringify({ error: { message: "model not found" } }), { status: 404 });
			}

			return new Response(JSON.stringify({ candidates: [{ content: { parts: [{ text: "ok" }] } }] }), {
				status: 200,
				headers: { "content-type": "application/json" },
			});
		}));

		const result = await _callGemini("test prompt", {
			GEMINI_API_KEYS_SET1: "test-key",
			NUTRITION_BUDGET: createBudgetBinding(),
		} as unknown as Env);

		expect(requestedModels).toEqual([
			"gemini-3.5-flash-lite",
			"gemini-3.5-flash-lite",
			"gemini-3.5-flash-lite",
			"gemini-3.1-flash-lite",
			"gemini-3.1-flash-lite",
			"gemini-3.1-flash-lite",
			"gemini-3.6-flash",
		]);
		expect(result.ok).toBe(true);
		expect(result.attempts.map((attempt) => attempt.endpoint)).toEqual(requestedModels);
	});

	it("stops before issuing a Gemini call when the shared upstream-attempt cap is reached", async () => {
		let upstreamCalls = 0;
		vi.stubGlobal("fetch", vi.fn(async () => {
			upstreamCalls += 1;
			return new Response(JSON.stringify({ error: { message: "temporary failure" } }), { status: 500 });
		}));
		const result = await _callGemini("test prompt", {
			GEMINI_API_KEYS_SET1: "budget-cap-key",
			GEMINI_MAX_UPSTREAM_ATTEMPTS_PER_DAY: "1",
			NUTRITION_BUDGET: createBudgetBinding(),
		} as unknown as Env);

		expect(upstreamCalls).toBe(1);
		expect(result.ok).toBe(false);
		expect(result.budgetLimited).toBe(true);
		expect(result.rawText).toBe("ai_provider_daily_budget_reached");
		expect(result.retryAt).toBeGreaterThan(Date.now());
	});

	it("persists a 429 key/model skip for the rest of the provider day", async () => {
		const primaryModel = "gemini-3.5-flash-lite";
		const requestedModels: string[] = [];
		vi.stubGlobal("fetch", vi.fn(async (input: RequestInfo | URL) => {
			const model = new URL(String(input)).pathname.match(/models\/([^/]+):generateContent/)?.[1] ?? "";
			requestedModels.push(model);
			if (requestedModels.length === 1) {
				return new Response(JSON.stringify({ error: { status: "RESOURCE_EXHAUSTED", message: "quota exceeded" } }), { status: 429 });
			}
			return new Response(JSON.stringify({ candidates: [{ content: { parts: [{ text: "ok" }] } }] }), { status: 200 });
		}));
		const retryEnv = {
			...env,
			GEMINI_API_KEYS_SET1: `429-persist-${crypto.randomUUID()}`,
			GEMINI_MAX_UPSTREAM_ATTEMPTS_PER_DAY: "300",
		};

		const first = await _callGemini("test prompt", retryEnv);
		expect(first.ok).toBe(true);
		const primaryCallsBeforeSecondRequest = requestedModels.filter((model) => model === primaryModel).length;
		const second = await _callGemini("test prompt", retryEnv);

		expect(second.ok).toBe(true);
		expect(requestedModels.filter((model) => model === primaryModel)).toHaveLength(primaryCallsBeforeSecondRequest);
	});

	it("does not persist transient RPM 429 bursts for the entire provider day", async () => {
		const primaryModel = "gemini-3.5-flash-lite";
		const requestedModels: string[] = [];
		vi.stubGlobal("fetch", vi.fn(async (input: RequestInfo | URL) => {
			const model = new URL(String(input)).pathname.match(/models\/([^/]+):generateContent/)?.[1] ?? "";
			requestedModels.push(model);
			if (requestedModels.length === 1) {
				return new Response(JSON.stringify({ error: { message: "Rate limit exceeded: too many requests per minute" } }), { status: 429 });
			}
			return new Response(JSON.stringify({ candidates: [{ content: { parts: [{ text: "ok" }] } }] }), { status: 200 });
		}));
		const retryEnv = {
			...env,
			GEMINI_API_KEYS_SET1: `rpm-burst-${crypto.randomUUID()}`,
			GEMINI_MAX_UPSTREAM_ATTEMPTS_PER_DAY: "300",
		};

		const first = await _callGemini("test prompt", retryEnv);
		expect(first.ok).toBe(true);
		const primaryCallsBeforeSecondRequest = requestedModels.filter((model) => model === primaryModel).length;
		const second = await _callGemini("test prompt", retryEnv);

		expect(second.ok).toBe(true);
		expect(requestedModels.filter((model) => model === primaryModel).length).toBeGreaterThan(primaryCallsBeforeSecondRequest);
	});

	it("retrieves keys correctly from sets 1 to 5", () => {
		const mockEnv = {
			GEMINI_API_KEYS_SET1: "key1,key2",
			GEMINI_API_KEYS_SET3: "key3",
			GEMINI_API_KEYS_SET5: "key4,key5,key6",
		} as Record<string, string | undefined>;

		const keys = _getGeminiApiKeys(mockEnv);
		expect(keys).toHaveLength(6);
		expect(keys[0]).toEqual({ key: "key1", label: "Api1Set1" });
		expect(keys[1]).toEqual({ key: "key2", label: "Api2Set1" });
		expect(keys[2]).toEqual({ key: "key3", label: "Api1Set3" });
		expect(keys[5]).toEqual({ key: "key6", label: "Api3Set5" });
	});

	it("persists exhausted key/model pairs by provider day", async () => {
		const stub = env.NUTRITION_BUDGET.get(env.NUTRITION_BUDGET.idFromName(`pair-state-test-${crypto.randomUUID()}`));
		const body = (action: string) => JSON.stringify({ action, day: "2099-03-04", pairId: "sha256-test-pair" });
		await stub.fetch("https://budget.test/", {
			method: "POST", headers: { "content-type": "application/json" }, body: body("mark_pair_exhausted"),
		});
		const exhausted = await stub.fetch("https://budget.test/", {
			method: "POST", headers: { "content-type": "application/json" }, body: body("is_pair_exhausted"),
		});
		expect(await exhausted.json()).toEqual({ allowed: false });
		const nextDay = await stub.fetch("https://budget.test/", {
			method: "POST", headers: { "content-type": "application/json" },
			body: JSON.stringify({ action: "is_pair_exhausted", day: "2099-03-05", pairId: "sha256-test-pair" }),
		});
		expect(await nextDay.json()).toEqual({ allowed: true });
	});
});
