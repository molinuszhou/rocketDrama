"""Stdlib-only tests of the production AST; never import app.main or load environment.

Pure helpers are executed verbatim. The small service harness replaces only database
I/O; it does NOT assert real PostgreSQL locking/migration behavior. Run with -B.
"""
from __future__ import annotations

import ast
import asyncio
import copy
import hashlib
import hmac
import json
import secrets
import unittest
from collections import Counter
from contextlib import contextmanager
from datetime import date
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch
from uuid import UUID


ROOT = Path(__file__).resolve().parents[1]
SERVICE_AST = ast.parse((ROOT / "app" / "service.py").read_text(encoding="utf-8-sig"))
HELPERS = {
    "lucky_wheel_policy", "lucky_wheel_tickets", "lucky_wheel_odds",
    "lucky_wheel_prize_for_ticket", "damped_reward_gems",
}
METHODS = {
    "lucky_wheel_status", "spin_lucky_wheel", "_lucky_wheel_payload", "_credit_gems",
    "_reward_units_to_micros", "_money", "_json",
}
NAMESPACE = {
    "Decimal": Decimal, "ROUND_HALF_UP": ROUND_HALF_UP, "UUID": UUID,
    "secrets": secrets, "json": json,
}
NODES = [ast.ImportFrom(module="__future__", names=[ast.alias(name="annotations")], level=0)]
for node in SERVICE_AST.body:
    if isinstance(node, ast.Assign) and any(
        isinstance(target, ast.Name) and target.id.startswith("LUCKY_WHEEL_")
        for target in node.targets
    ):
        NODES.append(node)
    elif isinstance(node, ast.FunctionDef) and node.name in HELPERS:
        NODES.append(node)
    elif isinstance(node, ast.ClassDef) and node.name == "ServiceError":
        NODES.append(node)
    elif isinstance(node, ast.ClassDef) and node.name == "RewardsService":
        selected = ast.ClassDef(
            name=node.name, bases=[], keywords=[], decorator_list=[],
            body=[method for method in node.body if isinstance(method, ast.FunctionDef) and method.name in METHODS],
        )
        NODES.append(selected)
exec(compile(ast.fix_missing_locations(ast.Module(body=NODES, type_ignores=[])), "production-wheel-ast", "exec"), NAMESPACE)
policy_rules = NAMESPACE["lucky_wheel_policy"]
tickets = NAMESPACE["lucky_wheel_tickets"]
odds = NAMESPACE["lucky_wheel_odds"]
select_prize = NAMESPACE["lucky_wheel_prize_for_ticket"]
damped = NAMESPACE["damped_reward_gems"]
ServiceError = NAMESPACE["ServiceError"]


class WheelPureTests(unittest.TestCase):
    def test_policy_fixed_and_unmigrated_disabled(self):
        self.assertEqual(policy_rules({}), {
            "enabled": False, "daily_limit": 5, "episodes_per_spin": 3, "requires_checkin": False,
        })
        self.assertTrue(policy_rules({"lucky_wheel_enabled": True})["enabled"])
        self.assertFalse(policy_rules({"lucky_wheel_enabled": False})["enabled"])

    def test_ticket_boundaries_and_no_checkin_gate(self):
        for episodes, available, remaining in [(0, 0, 3), (1, 0, 2), (2, 0, 1), (3, 1, 3), (14, 4, 1), (15, 5, 0), (99, 5, 0)]:
            with self.subTest(episodes=episodes):
                state = tickets(checked_in=False, episode_count=episodes, spins_used=0, enabled=True)
                self.assertEqual(state["spins_available"], available)
                self.assertEqual(state["episodes_to_next_spin"], remaining)

    def test_checkin_is_one_additive_ticket_not_a_prerequisite(self):
        for episodes in range(20):
            self.assertEqual(
                tickets(checked_in=True, episode_count=episodes, spins_used=0, enabled=True)["spins_available"],
                min(5, 1 + episodes // 3),
            )
        self.assertEqual(tickets(checked_in=True, episode_count=0, spins_used=0, enabled=True)["spins_available"], 1)
        self.assertEqual(tickets(checked_in=True, episode_count=12, spins_used=0, enabled=True)["episodes_to_next_spin"], 0)

    def test_used_tickets_disabled_and_negative_input(self):
        self.assertEqual(tickets(checked_in=False, episode_count=9, spins_used=2, enabled=True)["spins_available"], 1)
        self.assertEqual(tickets(checked_in=True, episode_count=99, spins_used=5, enabled=True)["spins_available"], 0)
        self.assertEqual(tickets(checked_in=True, episode_count=99, spins_used=9, enabled=True)["spins_available"], 0)
        self.assertEqual(tickets(checked_in=False, episode_count=-1, spins_used=-1, enabled=True), {
            "spins_available": 0, "spins_used": 0, "episodes_to_next_spin": 3,
        })
        self.assertEqual(tickets(checked_in=True, episode_count=9, spins_used=2, enabled=False), {
            "spins_available": 0, "spins_used": 2, "episodes_to_next_spin": 0,
        })

    def test_odds_complete_and_exhaustive_ticket_mapping(self):
        prizes = odds()
        self.assertEqual(len(prizes), 6)
        self.assertEqual(sum(prize["probability_bps"] for prize in prizes), 10000)
        self.assertEqual([prize["index"] for prize in prizes], list(range(6)))
        self.assertLessEqual(max(prize["base_reward_gems"] for prize in prizes), 1000)
        observed = Counter(select_prize(ticket)["index"] for ticket in range(10000))
        self.assertEqual(observed, {prize["index"]: prize["probability_bps"] for prize in prizes})
        self.assertEqual(select_prize(3999)["index"], 0)
        self.assertEqual(select_prize(4000)["index"], 1)
        self.assertEqual(select_prize(9999)["index"], 5)

    def test_odds_are_fresh_and_ticket_validation(self):
        prizes = odds()
        prizes[0]["probability_bps"] = 1
        self.assertEqual(odds()[0]["probability_bps"], 4000)
        for invalid in [-1, 10000, True, 1.5, "1", None]:
            with self.subTest(ticket=invalid), self.assertRaises(ValueError):
                select_prize(invalid)

    def test_six_damping_tiers_preserve_exact_threshold_semantics(self):
        policy = {"gems_earned_cap": 0}
        for tier in range(1, 6):
            policy[f"gem_damping_tier{tier}_threshold"] = tier * 100
            policy[f"gem_damping_tier{tier}_multiplier"] = str(Decimal(7 - tier) / 10)
        policy["gem_damping_tier6_multiplier"] = "0.1"
        for total, expected in [(0, 60), (99, 60), (100, 50), (199, 50), (200, 40), (300, 30), (400, 20), (499, 20), (500, 10)]:
            with self.subTest(total=total):
                self.assertEqual(damped(100, total, policy), expected)

    def test_damping_cap_zero_precision_and_legacy_fallback(self):
        self.assertEqual(damped(100, 95, {"gems_earned_cap": 100}), 5)
        self.assertEqual(damped(100, 100, {"gems_earned_cap": 100}), 0)
        self.assertEqual(damped(0, 0, {}), 0)
        self.assertEqual(damped(-1, 0, {}), 0)
        self.assertEqual(damped(50, 0, {"gem_damping_tier6_multiplier": "0.0001"}), 0)
        self.assertEqual(damped(100, 0, {"gem_damping_tier5_multiplier": "0.1234"}), 12)
        self.assertEqual(damped(100, 0, {}), 100)

    def test_market_conversion_and_money_rounding(self):
        service = NAMESPACE["RewardsService"]()
        for rate, digits, expected in [(1000000, 2, "0.01"), (5000000, 2, "0.05"), (16000000000, 0, "160"), (1000000, 2, "0.01")]:
            wallet = {"currency_micros_per_10000_gems": rate, "currency_fraction_digits": digits}
            self.assertEqual(service._money(service._reward_units_to_micros(100, wallet), wallet), expected)
        self.assertEqual(service._money(5000, {"currency_fraction_digits": 2}), "0.01")


class MemoryService(NAMESPACE["RewardsService"]):
    """Replace DB calls only; execute production wheel and credit methods verbatim."""
    def __init__(self):
        self.today = date(2026, 12, 1)
        self.policy = {"lucky_wheel_enabled": True}
        self.wallet = {"currency_micros_per_10000_gems": 1000000, "currency_fraction_digits": 2, "currency_code": "USD", "currency_symbol": "$"}
        self.users = {}
        self.receipts = {}
        self.ledger = {}
        self.episodes = {}
        self.checkins = set()
        self.queries = []
        self.fail_insert = False

    @contextmanager
    def _transaction(self):
        before = copy.deepcopy((self.users, self.receipts, self.ledger))
        try:
            yield self
        except Exception:
            self.users, self.receipts, self.ledger = before
            raise

    def _ensure_user(self, connection, user_id):
        self.users.setdefault(user_id, {"user_id": user_id, "total_gems_earned": 0, "cash_wallet_micros": 0})

    def _business_date(self):
        return self.today

    def _policy(self, connection):
        return self.policy

    def _wallet_policy(self, connection, user_id):
        return self.wallet

    def _daily_counter(self, connection, user_id, business_date, lock=False):
        return {"episode_count": self.episodes.get((user_id, business_date), 0)}

    def _snapshot(self, connection, user_id, business_date=None):
        day = business_date or self.today
        return {"business_date": day.isoformat(), "lucky_wheel": self._lucky_wheel_payload(
            connection, user_id, day, self.policy, self.users[user_id],
            self._daily_counter(connection, user_id, day),
            {} if (user_id, day) in self.checkins else None, self.wallet,
        )}

    def _one(self, connection, sql, params=()):
        self.queries.append(sql)
        if "FROM users" in sql:
            return self.users[params[0]]
        if "SELECT result_payload FROM lucky_wheel_spins" in sql:
            receipt = self.receipts.get((params[0], str(UUID(params[1]))))
            return {"result_payload": receipt["result"]} if receipt else None
        if "COUNT(*) AS count FROM lucky_wheel_spins" in sql:
            return {"count": sum(user == params[0] and receipt["day"] == params[1] for (user, ref), receipt in self.receipts.items())}
        if "FROM checkins" in sql:
            return {} if params in self.checkins else None
        if "SELECT id FROM ledger_entries" in sql:
            return {"id": 1} if params in self.ledger else None
        raise AssertionError(sql)

    def _execute(self, connection, sql, params=()):
        self.queries.append(sql)
        if "UPDATE users" in sql:
            cash, total, user_id = params
            self.users[user_id]["cash_wallet_micros"] += cash
            self.users[user_id]["total_gems_earned"] = total
        elif "INSERT INTO ledger_entries" in sql:
            user_id, entry_type, units, micros, ref_type, ref_id = params
            key = (user_id, ref_type, ref_id)
            if key in self.ledger:
                raise AssertionError("duplicate ledger entry")
            self.ledger[key] = {"units": units, "micros": micros, "type": entry_type}
        elif "INSERT INTO lucky_wheel_spins" in sql:
            if self.fail_insert:
                raise RuntimeError("simulated receipt insertion failure")
            user_id, ref, day, ordinal, index, base, units, micros, currency, payload = params
            key = (user_id, str(UUID(ref)))
            if key in self.receipts or any(user == user_id and row["day"] == day and row["ordinal"] == ordinal for (user, _), row in self.receipts.items()):
                raise AssertionError("duplicate spin key/ordinal")
            self.receipts[key] = {"day": day, "ordinal": ordinal, "result": json.loads(payload)}
        else:
            raise AssertionError(sql)
        return 1


REF = "7a6f681d-3570-497a-ae1e-1e61b2ea2a01"


class WheelServiceContractTests(unittest.TestCase):
    def setUp(self):
        self.service = MemoryService()
        self.service.episodes[("alice", self.service.today)] = 3

    def test_spin_receipt_and_snapshot_exact_fields(self):
        with patch.object(secrets, "randbelow", return_value=9999) as rng:
            response = self.service.spin_lucky_wheel("alice", REF)
        rng.assert_called_once_with(10000)
        self.assertEqual(set(response), {"snapshot", "result"})
        self.assertEqual(response["result"], {"action": "LUCKY_WHEEL", "prize_index": 5, "gems_added": 1000, "cash_added": "0.10", "duplicate": False})
        state = response["snapshot"]["lucky_wheel"]
        self.assertEqual(set(state), {"enabled", "spins_available", "spins_used", "daily_limit", "episodes_per_spin", "episodes_to_next_spin", "requires_checkin", "prizes"})
        self.assertEqual((state["spins_available"], state["spins_used"]), (0, 1))
        self.assertEqual(set(state["prizes"][0]), {"index", "label", "reward_gems", "reward_cash", "probability_bps"})
        self.assertEqual(self.service.users["alice"]["cash_wallet_micros"], 100000)
        self.assertIn("FOR UPDATE", self.service.queries[0])
        self.assertEqual(len(self.service.ledger), 1)

    def test_duplicate_stable_canonical_uuid_across_days_and_disable(self):
        with patch.object(secrets, "randbelow", return_value=4000) as rng:
            original = self.service.spin_lucky_wheel("alice", REF)["result"]
            self.service.today = date(2026, 12, 2)
            self.service.policy["lucky_wheel_enabled"] = False
            self.service.wallet["currency_micros_per_10000_gems"] = 9000000
            retry = self.service.spin_lucky_wheel("alice", REF.upper())["result"]
        self.assertEqual(rng.call_count, 1)
        self.assertEqual(retry, {**original, "duplicate": True})
        self.assertEqual(len(self.service.ledger), 1)
        self.assertEqual(len(self.service.receipts), 1)

    def test_uuid_scoped_to_user(self):
        self.service.episodes[("bob", self.service.today)] = 3
        with patch.object(secrets, "randbelow", return_value=0):
            self.service.spin_lucky_wheel("alice", REF)
            self.service.spin_lucky_wheel("bob", REF)
        self.assertEqual(len(self.service.ledger), 2)
        self.assertEqual(len(self.service.receipts), 2)

    def test_no_ticket_and_daily_cap_do_not_draw_or_charge(self):
        self.service.episodes[("alice", self.service.today)] = 0
        with patch.object(secrets, "randbelow") as rng, self.assertRaises(ServiceError) as error:
            self.service.spin_lucky_wheel("alice", REF)
        self.assertEqual(error.exception.code, 2521)
        rng.assert_not_called()
        self.service.episodes[("alice", self.service.today)] = 100
        with patch.object(secrets, "randbelow", return_value=0):
            for number in range(1, 6):
                self.service.spin_lucky_wheel("alice", str(UUID(int=number)))
        with patch.object(secrets, "randbelow") as rng, self.assertRaises(ServiceError) as error:
            self.service.spin_lucky_wheel("alice", REF)
        self.assertEqual(error.exception.status_code, 429)
        self.assertEqual(error.exception.code, 2522)
        rng.assert_not_called()
        self.assertEqual(len(self.service.receipts), 5)
        self.assertTrue(all(item["micros"] >= 0 for item in self.service.ledger.values()))

    def test_checkin_only_ticket_and_no_daily_carryover(self):
        self.service.episodes[("alice", self.service.today)] = 0
        self.service.checkins.add(("alice", self.service.today))
        with patch.object(secrets, "randbelow", return_value=0):
            self.service.spin_lucky_wheel("alice", REF)
        self.service.today = date(2026, 12, 2)
        with self.assertRaises(ServiceError) as error:
            self.service.spin_lucky_wheel("alice", str(UUID(int=2)))
        self.assertEqual(error.exception.code, 2521)
        self.assertEqual(self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]["spins_used"], 0)

    def test_zero_damped_reward_still_consumes_ticket_and_has_receipt(self):
        self.service.policy["gems_earned_cap"] = 1
        self.service._ensure_user(self.service, "alice")
        self.service.users["alice"]["total_gems_earned"] = 1
        with patch.object(secrets, "randbelow", return_value=9999):
            response = self.service.spin_lucky_wheel("alice", REF)
        self.assertEqual(response["result"]["gems_added"], 0)
        self.assertEqual(response["result"]["cash_added"], "0.00")
        self.assertEqual(response["snapshot"]["lucky_wheel"]["spins_used"], 1)
        self.assertEqual(len(self.service.ledger), 1)
        self.assertEqual(response["snapshot"]["lucky_wheel"]["prizes"][5]["reward_gems"], 0)

    def test_failed_receipt_rolls_back_credit_and_ticket(self):
        self.service.fail_insert = True
        with patch.object(secrets, "randbelow", return_value=9999), self.assertRaises(RuntimeError):
            self.service.spin_lucky_wheel("alice", REF)
        self.assertEqual(self.service.users, {})
        self.assertEqual(self.service.ledger, {})
        self.assertEqual(self.service.receipts, {})

    def test_invalid_uuid_disabled_and_unmigrated_fail_closed(self):
        with self.assertRaises(ServiceError) as error:
            self.service.spin_lucky_wheel("alice", "not-a-uuid")
        self.assertEqual(error.exception.status_code, 422)
        self.service.policy = {}
        with self.assertRaises(ServiceError) as error:
            self.service.spin_lucky_wheel("alice", REF)
        self.assertEqual(error.exception.code, 2520)
        state = self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]
        self.assertFalse(state["enabled"])
        self.assertEqual(state["spins_available"], 0)
        self.assertFalse(any("lucky_wheel_spins" in query for query in self.service.queries))


MAIN_AST = ast.parse((ROOT / "app" / "main.py").read_text(encoding="utf-8-sig"))
MIDDLEWARE_NODE = copy.deepcopy(next(node for node in MAIN_AST.body if isinstance(node, ast.AsyncFunctionDef) and node.name == "require_user_session"))
MIDDLEWARE_NODE.decorator_list = []


class WheelSessionTests(unittest.TestCase):
    def invoke(self, path, payload, authorization=None):
        verified = []
        next_called = []
        def verify(user, token):
            verified.append((user, token))
            if user != "alice" or token != "Bearer valid-for-alice":
                raise ServiceError(1904, "invalid session", 401)
        namespace = {"settings": SimpleNamespace(require_user_session=False), "service": SimpleNamespace(verify_user_session=verify), "json": json, "ServiceError": ServiceError, "JSONResponse": lambda **kwargs: kwargs}
        module = ast.Module(body=[ast.ImportFrom(module="__future__", names=[ast.alias(name="annotations")], level=0), MIDDLEWARE_NODE], type_ignores=[])
        exec(compile(ast.fix_missing_locations(module), "production-session-ast", "exec"), namespace)
        async def body():
            return json.dumps(payload).encode()
        request = SimpleNamespace(url=SimpleNamespace(path=path), headers={"authorization": authorization} if authorization else {}, method="POST", body=body)
        async def next_handler(req):
            next_called.append(True)
            return "ok"
        result = asyncio.run(namespace["require_user_session"](request, next_handler))
        return result, verified, next_called

    def test_both_new_routes_require_session_even_without_protocol_header(self):
        for path in ["/v2/lucky-wheel/status", "/v2/lucky-wheel/spin", "/v2/lucky-wheel/spin/"]:
            with self.subTest(path=path):
                result, verified, downstream = self.invoke(path, {"user_id": "alice"})
                self.assertEqual(result["status_code"], 401)
                self.assertEqual(verified, [("alice", None)])
                self.assertFalse(downstream)

    def test_matching_identity_session_passes_but_other_identity_rejected(self):
        result, verified, downstream = self.invoke("/v2/lucky-wheel/spin", {"user_id": "alice", "reference_id": REF}, "Bearer valid-for-alice")
        self.assertEqual(result, "ok")
        self.assertTrue(downstream)
        result, _, downstream = self.invoke("/v2/lucky-wheel/status", {"user_id": "bob"}, "Bearer valid-for-alice")
        self.assertEqual(result["status_code"], 401)
        self.assertFalse(downstream)

    def test_malformed_identity_body_and_legacy_optout(self):
        for body, code in [([], 400), ({}, 401), ({"user_id": " "}, 401)]:
            result, _, downstream = self.invoke("/v2/lucky-wheel/status", body)
            self.assertEqual(result["status_code"], code)
            self.assertFalse(downstream)
        self.assertEqual(self.invoke("/v2/watch-events", {"user_id": "alice"})[0], "ok")
        self.assertEqual(self.invoke("/v2/bootstrap", {"user_id": "alice"})[0], "ok")

    def test_routes_declared_as_post_not_exempted(self):
        declared = {}
        for node in MAIN_AST.body:
            if isinstance(node, ast.FunctionDef):
                for decorator in node.decorator_list:
                    if isinstance(decorator, ast.Call) and isinstance(decorator.func, ast.Attribute) and decorator.args and isinstance(decorator.args[0], ast.Constant):
                        declared[decorator.args[0].value] = decorator.func.attr
        self.assertEqual(declared["/v2/lucky-wheel/status"], "post")
        self.assertEqual(declared["/v2/lucky-wheel/spin"], "post")


if __name__ == "__main__":
    unittest.main(verbosity=2)
