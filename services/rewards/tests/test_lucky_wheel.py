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
    "_reward_units_to_micros", "_money", "_usd_reference_money", "_json",
    "_lucky_wheel_reference", "_validate_lucky_wheel_ad_event", "_require_lucky_wheel_ticket",
    "complete_rewarded_ad", "_rewarded_action", "_link_rewarded_event", "_settle_rewarded_payload",
    "settle_rewarded_fallback", "settle_interstitial_incentive", "record_rewarded_skipped",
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
            "enabled": False, "daily_limit": 5, "episodes_per_spin": 3,
            "requires_checkin": False, "requires_rewarded_ad": True,
        })
        self.assertFalse(policy_rules({"lucky_wheel_enabled": True})["enabled"])
        self.assertTrue(policy_rules({"lucky_wheel_enabled": True, "lucky_wheel_rewarded_ad_required": True})["enabled"])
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
        self.settings = SimpleNamespace(allow_debug_ad_proof=False)
        self.policy = {"lucky_wheel_enabled": True, "lucky_wheel_rewarded_ad_required": True, "rv_daily_limit": 0}
        self.wallet = {"currency_micros_per_10000_gems": 1000000, "usd_micros_per_10000_gems": 1000000, "currency_fraction_digits": 2, "currency_code": "USD", "currency_symbol": "$"}
        self.users = {}
        self.receipts = {}
        self.ledger = {}
        self.ad_events = {}
        self.counters = {}
        self.episodes = {}
        self.checkins = set()
        self.queries = []
        self.fail_insert = False

    @contextmanager
    def _transaction(self):
        before = copy.deepcopy((self.users, self.receipts, self.ledger, self.ad_events, self.counters))
        try:
            yield self
        except Exception:
            self.users, self.receipts, self.ledger, self.ad_events, self.counters = before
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
        counter = self.counters.setdefault((user_id, business_date), {"rv_count": 0, "rewarded_decline_count": 0})
        counter["episode_count"] = self.episodes.get((user_id, business_date), 0)
        return counter

    def _award_achievements_if_due(self, *args):
        raise AssertionError("wheel authorization must not award Crown or other cash")

    def authorize(self, user_id, reference_id, ad_event_id=None):
        event_id = ad_event_id or f"rewarded-{user_id}-{UUID(reference_id)}"
        return self.complete_rewarded_ad(
            user_id=user_id, ad_event_id=event_id, placement_id="rv_lucky_wheel_spin",
            target_id=reference_id, episode_index=None, proof=None, timestamp_ms=None,
        ), event_id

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
        if "FROM rewarded_ad_events" in sql:
            event = self.ad_events.get(params[0])
            if "SELECT result_payload" in sql:
                return {"result_payload": event["result_payload"]} if event else None
            return event
        if "SELECT result_payload FROM lucky_wheel_spins" in sql:
            receipt = self.receipts.get((params[0], str(UUID(params[1]))))
            return {"result_payload": receipt["result"]} if receipt else None
        if "FROM lucky_wheel_spins WHERE ad_event_id" in sql:
            return {"exists": 1} if any(row.get("ad_event_id") == params[0] for row in self.receipts.values()) else None
        if "COUNT(*) AS count FROM lucky_wheel_spins" in sql:
            return {"count": sum(user == params[0] and receipt["day"] == params[1] for (user, ref), receipt in self.receipts.items())}
        if "FROM checkins" in sql:
            return {} if params in self.checkins else None
        if "SELECT id FROM ledger_entries" in sql:
            return {"id": 1} if params in self.ledger else None
        raise AssertionError(sql)

    def _execute(self, connection, sql, params=()):
        self.queries.append(sql)
        if "INSERT INTO rewarded_ad_events" in sql:
            event_id, user, day, placement, target, timestamp, method, payload = params
            if event_id in self.ad_events:
                raise AssertionError("duplicate ad event")
            self.ad_events[event_id] = {"user_id": user, "business_date": day, "placement_id": placement,
                                       "target_id": target, "verification_method": method, "result_payload": json.loads(payload)}
        elif "UPDATE rewarded_ad_events SET result_payload" in sql:
            payload, event_id = params
            self.ad_events[event_id]["result_payload"] = json.loads(payload)
        elif "UPDATE daily_counters" in sql:
            counter = self._daily_counter(connection, *params)
            if "rv_count = rv_count + 1" in sql:
                counter["rv_count"] += 1
                counter["rewarded_decline_count"] = 0
            else:
                counter["rewarded_decline_count"] += 1
        elif "UPDATE users" in sql:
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
            user_id, ref, day, ordinal, index, base, units, micros, currency, payload, event_id = params
            key = (user_id, str(UUID(ref)))
            if key in self.receipts or any(user == user_id and row["day"] == day and row["ordinal"] == ordinal for (user, _), row in self.receipts.items()):
                raise AssertionError("duplicate spin key/ordinal")
            if event_id not in self.ad_events or any(row.get("ad_event_id") == event_id for row in self.receipts.values()):
                raise AssertionError("simulated FK/unique event violation")
            self.receipts[key] = {"day": day, "ordinal": ordinal, "result": json.loads(payload), "ad_event_id": event_id}
        else:
            raise AssertionError(sql)
        return 1


REF = "7a6f681d-3570-497a-ae1e-1e61b2ea2a01"


class WheelServiceContractTests(unittest.TestCase):
    def setUp(self):
        self.service = MemoryService()
        self.service.episodes[("alice", self.service.today)] = 3

    def spin(self, user_id, reference_id):
        _, event_id = self.service.authorize(user_id, reference_id)
        return self.service.spin_lucky_wheel(user_id, reference_id, event_id)

    def test_spin_receipt_and_snapshot_exact_fields(self):
        with patch.object(secrets, "randbelow", return_value=9999) as rng:
            response = self.spin("alice", REF)
        rng.assert_called_once_with(10000)
        self.assertEqual(set(response), {"snapshot", "result"})
        self.assertEqual(response["result"], {"action": "LUCKY_WHEEL", "prize_index": 5, "gems_added": 1000, "cash_added": "0.10", "duplicate": False})
        state = response["snapshot"]["lucky_wheel"]
        self.assertEqual(set(state), {"enabled", "spins_available", "spins_used", "daily_limit", "episodes_per_spin", "episodes_to_next_spin", "requires_checkin", "requires_rewarded_ad", "prizes"})
        self.assertEqual((state["spins_available"], state["spins_used"]), (0, 1))
        self.assertEqual(set(state["prizes"][0]), {"index", "label", "reward_gems", "reward_cash", "probability_bps"})
        self.assertEqual(self.service.users["alice"]["cash_wallet_micros"], 100000)
        self.assertIn("FOR UPDATE", self.service.queries[0])
        self.assertEqual(len(self.service.ledger), 1)

    def test_duplicate_stable_canonical_uuid_across_days_and_disable(self):
        with patch.object(secrets, "randbelow", return_value=4000) as rng:
            original = self.spin("alice", REF)["result"]
            self.service.today = date(2026, 12, 2)
            self.service.policy["lucky_wheel_enabled"] = False
            self.service.wallet["currency_micros_per_10000_gems"] = 9000000
            retry = self.spin("alice", REF.upper())["result"]
        self.assertEqual(rng.call_count, 1)
        self.assertEqual(retry, {**original, "duplicate": True})
        self.assertEqual(len(self.service.ledger), 1)
        self.assertEqual(len(self.service.receipts), 1)

    def test_uuid_scoped_to_user(self):
        self.service.episodes[("bob", self.service.today)] = 3
        with patch.object(secrets, "randbelow", return_value=0):
            self.spin("alice", REF)
            self.spin("bob", REF)
        self.assertEqual(len(self.service.ledger), 2)
        self.assertEqual(len(self.service.receipts), 2)

    def test_no_ticket_and_daily_cap_do_not_draw_or_charge(self):
        self.service.episodes[("alice", self.service.today)] = 0
        with patch.object(secrets, "randbelow") as rng, self.assertRaises(ServiceError) as error:
            self.spin("alice", REF)
        self.assertEqual(error.exception.code, 2521)
        rng.assert_not_called()
        self.service.episodes[("alice", self.service.today)] = 100
        with patch.object(secrets, "randbelow", return_value=0):
            for number in range(1, 6):
                self.spin("alice", str(UUID(int=number)))
        with patch.object(secrets, "randbelow") as rng, self.assertRaises(ServiceError) as error:
            self.spin("alice", REF)
        self.assertEqual(error.exception.status_code, 429)
        self.assertEqual(error.exception.code, 2522)
        rng.assert_not_called()
        self.assertEqual(len(self.service.receipts), 5)
        self.assertTrue(all(item["micros"] >= 0 for item in self.service.ledger.values()))

    def test_checkin_only_ticket_and_no_daily_carryover(self):
        self.service.episodes[("alice", self.service.today)] = 0
        self.service.checkins.add(("alice", self.service.today))
        with patch.object(secrets, "randbelow", return_value=0):
            self.spin("alice", REF)
        self.service.today = date(2026, 12, 2)
        with self.assertRaises(ServiceError) as error:
            self.spin("alice", str(UUID(int=2)))
        self.assertEqual(error.exception.code, 2521)
        self.assertEqual(self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]["spins_used"], 0)

    def test_zero_damped_reward_still_consumes_ticket_and_has_receipt(self):
        self.service.policy["gems_earned_cap"] = 1
        self.service._ensure_user(self.service, "alice")
        self.service.users["alice"]["total_gems_earned"] = 1
        with patch.object(secrets, "randbelow", return_value=9999):
            response = self.spin("alice", REF)
        self.assertEqual(response["result"]["gems_added"], 0)
        self.assertEqual(response["result"]["cash_added"], "0.00")
        self.assertEqual(response["snapshot"]["lucky_wheel"]["spins_used"], 1)
        self.assertEqual(len(self.service.ledger), 1)
        self.assertEqual(response["snapshot"]["lucky_wheel"]["prizes"][5]["reward_gems"], 0)

    def test_failed_receipt_rolls_back_credit_and_ticket(self):
        _, event_id = self.service.authorize("alice", REF)
        before = copy.deepcopy(self.service.users)
        self.service.fail_insert = True
        with patch.object(secrets, "randbelow", return_value=9999), self.assertRaises(RuntimeError):
            self.service.spin_lucky_wheel("alice", REF, event_id)
        self.assertEqual(self.service.users, before)
        self.assertEqual(self.service.ledger, {})
        self.assertEqual(self.service.receipts, {})
        self.assertIn(event_id, self.service.ad_events)

    def test_invalid_uuid_disabled_and_unmigrated_fail_closed(self):
        with self.assertRaises(ServiceError) as error:
            self.service.spin_lucky_wheel("alice", "not-a-uuid", "fake-event")
        self.assertEqual(error.exception.status_code, 422)
        self.service.policy = {}
        with self.assertRaises(ServiceError) as error:
            self.service.spin_lucky_wheel("alice", REF, "fake-event")
        self.assertEqual(error.exception.code, 2520)
        state = self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]
        self.assertFalse(state["enabled"])
        self.assertEqual(state["spins_available"], 0)
        self.assertFalse(any("lucky_wheel_spins" in query for query in self.service.queries))


class WheelRewardedAuthorizationTests(unittest.TestCase):
    def setUp(self):
        self.service = MemoryService()
        self.service.episodes[("alice", self.service.today)] = 15

    def assert_rejected_without_settlement(self, call, code=2524):
        before = copy.deepcopy((self.service.ledger, self.service.receipts, self.service.ad_events))
        with patch.object(secrets, "randbelow") as rng, self.assertRaises(ServiceError) as error:
            call()
        self.assertEqual(error.exception.code, code)
        rng.assert_not_called()
        self.assertEqual((self.service.ledger, self.service.receipts, self.service.ad_events), before)

    def complete(self, **changes):
        arguments = dict(user_id="alice", ad_event_id="rewarded-test-event", placement_id="rv_lucky_wheel_spin",
                         target_id=REF, episode_index=None, proof=None, timestamp_ms=None)
        arguments.update(changes)
        return self.service.complete_rewarded_ad(**arguments)

    def test_complete_authorizes_zero_without_draw_credit_or_ticket_use(self):
        with patch.object(secrets, "randbelow") as rng:
            result = self.complete()["result"]
        rng.assert_not_called()
        self.assertEqual(result["action"], "LUCKY_WHEEL_AUTH")
        self.assertEqual(result["gems_added"], 0)
        self.assertEqual(result["cash_added"], "0.00")
        self.assertEqual(result["cash_added_usd_reference"], "0.00")
        self.assertEqual(result["achievements_awarded"], [])
        self.assertEqual(self.service.users["alice"]["cash_wallet_micros"], 0)
        self.assertEqual(self.service.ledger, {})
        self.assertEqual(self.service.receipts, {})
        self.assertEqual(self.service.counters[("alice", self.service.today)]["rv_count"], 1)
        event = self.service.ad_events["rewarded-test-event"]
        self.assertEqual(event["verification_method"], "client_reward_callback")
        self.assertEqual(event["target_id"], REF)
        self.assertEqual(self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]["spins_available"], 5)

    def test_complete_retry_is_scoped_idempotent_and_does_not_increment_counter(self):
        original = self.complete()
        retry = self.complete(target_id=REF.upper())
        self.assertTrue(retry["idempotent"])
        # reset_int_timer is the existing transient complete flag, not stored in receipts.
        self.assertEqual(retry["result"], {key: value for key, value in original["result"].items() if key != "reset_int_timer"})
        self.assertEqual(self.service.counters[("alice", self.service.today)]["rv_count"], 1)
        self.service.today = date(2026, 12, 2)
        self.service.policy["lucky_wheel_enabled"] = False
        self.assertTrue(self.complete()["idempotent"])

    def test_no_ad_missing_id_or_fake_event_cannot_spin(self):
        for event_id in [None, "", "short", "not-real-ad-event"]:
            with self.subTest(event_id=event_id):
                self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", REF, event_id))
        with self.assertRaises(TypeError):
            self.service.spin_lucky_wheel("alice", REF)

    def test_event_scope_method_and_confirmation_are_mandatory(self):
        _, event_id = self.service.authorize("alice", REF)
        original = copy.deepcopy(self.service.ad_events[event_id])
        variations = [
            {"user_id": "bob"}, {"placement_id": "rv_crown_upgrade"},
            {"target_id": str(UUID(int=2))}, {"target_id": None}, {"target_id": "invalid"},
            {"verification_method": "interstitial_fallback"}, {"verification_method": "interstitial_incentive"},
            {"verification_method": "debug_test_callback"}, {"verification_method": "pending"},
            {"verification_method": "skipped"}, {"result_payload": None},
            {"result_payload": {}}, {"result_payload": {"action": "LUCKY_WHEEL_AUTH"}},
            {"result_payload": {"action": "CROWN_UPGRADE", "gems_added": 0}},
            {"result_payload": {"action": "LUCKY_WHEEL_AUTH", "gems_added": 50}},
        ]
        for variation in variations:
            with self.subTest(variation=variation):
                self.service.ad_events[event_id] = {**original, **variation}
                self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", REF, event_id))

    def test_debug_callback_only_when_explicitly_enabled_and_client_still_accepted(self):
        self.service.settings.allow_debug_ad_proof = True
        _, event_id = self.service.authorize("alice", REF)
        self.assertEqual(self.service.ad_events[event_id]["verification_method"], "debug_test_callback")
        self.service.settings.allow_debug_ad_proof = False
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", REF, event_id))
        self.service.settings.allow_debug_ad_proof = True
        self.assertFalse(self.service.spin_lucky_wheel("alice", REF, event_id)["result"]["duplicate"])
        ref2 = str(UUID(int=2))
        self.service.settings.allow_debug_ad_proof = False
        _, client_event = self.service.authorize("alice", ref2)
        self.service.settings.allow_debug_ad_proof = True
        self.assertFalse(self.service.spin_lucky_wheel("alice", ref2, client_event)["result"]["duplicate"])

    def test_complete_cannot_borrow_other_user_placement_or_target_event(self):
        self.complete()
        for changes in [{"user_id": "bob"}, {"placement_id": "rv_episode_pass"}, {"target_id": str(UUID(int=2))}]:
            with self.subTest(changes=changes):
                self.assert_rejected_without_settlement(lambda: self.complete(**changes))
        self.service.ad_events["rewarded-test-event"]["placement_id"] = "rv_crown_upgrade"
        self.assert_rejected_without_settlement(self.complete)

    def test_complete_rejects_invalid_target_no_ticket_disabled_or_053_only(self):
        for target in [None, "not-a-uuid", ""]:
            with self.subTest(target=target):
                self.assert_rejected_without_settlement(lambda: self.complete(target_id=target), 2523)
        self.service.episodes[("alice", self.service.today)] = 0
        self.assert_rejected_without_settlement(self.complete, 2521)
        self.service.episodes[("alice", self.service.today)] = 15
        self.service.policy["lucky_wheel_enabled"] = False
        self.assert_rejected_without_settlement(self.complete, 2520)
        self.service.policy["lucky_wheel_enabled"] = True
        del self.service.policy["lucky_wheel_rewarded_ad_required"]
        self.assert_rejected_without_settlement(self.complete, 2520)
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", REF, "fake-event"), 2520)
        state = self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]
        self.assertFalse(state["enabled"])
        self.assertTrue(state["requires_rewarded_ad"])

    def test_fallback_organic_and_existing_fallback_receipt_cannot_authorize(self):
        arguments = dict(user_id="alice", interstitial_event_id="already-shown-event",
                         original_placement_id="rv_lucky_wheel_spin", target_id=REF, episode_index=None)
        for method in [self.service.settle_rewarded_fallback, self.service.settle_interstitial_incentive]:
            with self.subTest(method=method.__name__):
                self.assert_rejected_without_settlement(lambda: method(**arguments))
        self.assertFalse(any("rewarded_fallback_grants" in query for query in self.service.queries))

    def test_skipped_or_unconfirmed_ads_do_not_create_authorization_or_consume_ticket(self):
        before = self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]
        response = self.service.record_rewarded_skipped("alice", "rv_lucky_wheel_spin")
        self.assertEqual(response["snapshot"]["lucky_wheel"], before)
        self.assertEqual(self.service.ad_events, {})
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", REF, "skipped-ad-event"))
        self.assertEqual(self.service.counters[("alice", self.service.today)]["rewarded_decline_count"], 1)

    def test_same_ad_cannot_spin_two_reference_uuids_or_users(self):
        _, event_id = self.service.authorize("alice", REF)
        first = self.service.spin_lucky_wheel("alice", REF, event_id)
        self.assertFalse(first["result"]["duplicate"])
        ref2 = str(UUID(int=2))
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", ref2, event_id))
        self.service.episodes[("bob", self.service.today)] = 3
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("bob", REF, event_id))
        # Even a corrupt ledger target cannot defeat the server's consumed-event check.
        self.service.ad_events[event_id]["target_id"] = ref2
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", ref2, event_id), 2525)
        self.assertEqual(len(self.service.receipts), 1)
        self.assertEqual(len(self.service.ledger), 1)

    def test_same_reference_different_ad_returns_receipt_not_second_draw(self):
        _, first_ad = self.service.authorize("alice", REF)
        _, second_ad = self.service.authorize("alice", REF, "second-rewarded-ad")
        with patch.object(secrets, "randbelow", return_value=0) as rng:
            first = self.service.spin_lucky_wheel("alice", REF, first_ad)["result"]
            retry = self.service.spin_lucky_wheel("alice", REF, second_ad)["result"]
        self.assertEqual(retry, {**first, "duplicate": True})
        self.assertEqual(rng.call_count, 1)
        self.assertEqual(self.service.receipts[("alice", REF)]["ad_event_id"], first_ad)
        self.assert_rejected_without_settlement(lambda: self.service.authorize("alice", REF, "third-rewarded-ad"), 2525)

    def test_legacy_null_ad_receipt_readable_before_and_after_054_across_days(self):
        self.service._ensure_user(self.service, "alice")
        legacy_result = {"action": "LUCKY_WHEEL", "prize_index": 0, "gems_added": 50, "cash_added": "0.01", "duplicate": False}
        self.service.receipts[("alice", REF)] = {"day": self.service.today, "ordinal": 1, "result": legacy_result, "ad_event_id": None}
        del self.service.policy["lucky_wheel_rewarded_ad_required"]
        state = self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]
        self.assertEqual(state["spins_used"], 1)
        self.assertFalse(state["enabled"])
        with patch.object(secrets, "randbelow") as rng:
            for day, ready in [(date(2026, 12, 1), False), (date(2026, 12, 2), True)]:
                self.service.today = day
                if ready:
                    self.service.policy["lucky_wheel_rewarded_ad_required"] = True
                result = self.service.spin_lucky_wheel("alice", REF.upper(), "legacy-receipt-read")["result"]
                self.assertEqual(result, {**legacy_result, "duplicate": True})
        rng.assert_not_called()
        self.assertEqual(self.service.ledger, {})
        self.assertEqual(self.service.ad_events, {})

    def test_authorization_can_cross_day_but_current_day_ticket_still_required(self):
        _, event_id = self.service.authorize("alice", REF)
        self.service.today = date(2026, 12, 2)
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", REF, event_id), 2521)
        self.service.episodes[("alice", self.service.today)] = 3
        self.assertFalse(self.service.spin_lucky_wheel("alice", REF, event_id)["result"]["duplicate"])

    def test_zero_authorization_settlement_has_no_credit_side_effect(self):
        self.service._ensure_user(self.service, "alice")
        self.assertEqual(self.service._settle_rewarded_payload(
            connection=self.service, user_id="alice", business_date=self.service.today,
            placement_id="rv_lucky_wheel_spin", target_id=REF, ad_event_id="rewarded-test-event",
            payload={"action": "LUCKY_WHEEL_AUTH", "gems_added": 0},
        ), 0)
        self.assertEqual(self.service.ledger, {})
        self.assertEqual(self.service.receipts, {})

    def test_two_authorizations_do_not_reserve_extra_tickets_or_bypass_spin_quota(self):
        self.service.episodes[("alice", self.service.today)] = 3
        ref2 = str(UUID(int=2))
        _, event1 = self.service.authorize("alice", REF)
        _, event2 = self.service.authorize("alice", ref2)
        self.assertEqual(self.service.lucky_wheel_status("alice")["snapshot"]["lucky_wheel"]["spins_available"], 1)
        self.service.spin_lucky_wheel("alice", REF, event1)
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", ref2, event2), 2521)
        self.service.episodes[("alice", self.service.today)] = 6
        self.assertFalse(self.service.spin_lucky_wheel("alice", ref2, event2)["result"]["duplicate"])

    def test_spin_rechecks_disabled_policy_after_successful_completion(self):
        _, event_id = self.service.authorize("alice", REF)
        self.service.policy["lucky_wheel_enabled"] = False
        self.assert_rejected_without_settlement(lambda: self.service.spin_lucky_wheel("alice", REF, event_id), 2520)

    def test_receipt_failure_keeps_authorization_reusable_for_one_retry(self):
        _, event_id = self.service.authorize("alice", REF)
        self.service.fail_insert = True
        with self.assertRaises(RuntimeError):
            self.service.spin_lucky_wheel("alice", REF, event_id)
        self.assertEqual(self.service.ledger, {})
        self.assertEqual(self.service.receipts, {})
        self.assertIn(event_id, self.service.ad_events)
        self.service.fail_insert = False
        self.assertFalse(self.service.spin_lucky_wheel("alice", REF, event_id)["result"]["duplicate"])
        self.assertTrue(self.service.spin_lucky_wheel("alice", REF, event_id)["result"]["duplicate"])
        self.assertEqual(len(self.service.ledger), 1)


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

    def test_wheel_complete_requires_matching_session_even_with_legacy_optout(self):
        for path in ["/v2/ads/rewarded/complete", "/v2/ads/rewarded/complete/"]:
            payload = {"user_id": "alice", "placement_id": "rv_lucky_wheel_spin", "target_id": REF}
            result, verified, downstream = self.invoke(path, payload)
            self.assertEqual(result["status_code"], 401)
            self.assertEqual(verified, [("alice", None)])
            self.assertFalse(downstream)
            result, _, downstream = self.invoke(path, payload, "Bearer valid-for-alice")
            self.assertEqual(result, "ok")
            self.assertTrue(downstream)
            result, _, downstream = self.invoke(path, {**payload, "user_id": "bob"}, "Bearer valid-for-alice")
            self.assertEqual(result["status_code"], 401)
            self.assertFalse(downstream)
        self.assertEqual(self.invoke("/v2/ads/rewarded/complete", {"user_id": "alice", "placement_id": "rv_episode_pass"})[0], "ok")

    def test_routes_declared_as_post_not_exempted(self):
        declared = {}
        for node in MAIN_AST.body:
            if isinstance(node, ast.FunctionDef):
                for decorator in node.decorator_list:
                    if isinstance(decorator, ast.Call) and isinstance(decorator.func, ast.Attribute) and decorator.args and isinstance(decorator.args[0], ast.Constant):
                        declared[decorator.args[0].value] = decorator.func.attr
        self.assertEqual(declared["/v2/lucky-wheel/status"], "post")
        self.assertEqual(declared["/v2/lucky-wheel/spin"], "post")


class WheelSchemaMigrationTests(unittest.TestCase):
    def test_request_fields_required_and_route_passes_ad_event(self):
        schema = ast.parse((ROOT / "app" / "schemas.py").read_text(encoding="utf-8-sig"))
        classes = {node.name: node for node in schema.body if isinstance(node, ast.ClassDef)}
        status_fields = {node.target.id: node for node in classes["LuckyWheelStatusRequest"].body if isinstance(node, ast.AnnAssign)}
        spin_fields = {node.target.id: node for node in classes["LuckyWheelSpinRequest"].body if isinstance(node, ast.AnnAssign)}
        self.assertEqual(set(status_fields) | set(spin_fields), {"user_id", "reference_id", "ad_event_id"})
        self.assertIsNone(spin_fields["reference_id"].value)
        self.assertEqual(spin_fields["reference_id"].annotation.id, "UUID")
        for field in [status_fields["user_id"], spin_fields["ad_event_id"]]:
            self.assertEqual(field.value.func.id, "Field")
            self.assertEqual(field.value.args, [])
            self.assertNotIn("default", {keyword.arg for keyword in field.value.keywords})
        method = next(node for node in MAIN_AST.body if isinstance(node, ast.FunctionDef) and node.name == "lucky_wheel_spin")
        call = next(node for node in ast.walk(method) if isinstance(node, ast.Call) and isinstance(node.func, ast.Attribute) and node.func.attr == "spin_lucky_wheel")
        self.assertEqual(len(call.args), 3)
        self.assertEqual(call.args[2].attr, "ad_event_id")
        state = classes["LuckyWheelState"]
        self.assertTrue(any(isinstance(node, ast.AnnAssign) and node.target.id == "requires_rewarded_ad" for node in state.body))
        rewarded = next(node for node in schema.body if isinstance(node, ast.Assign) and node.targets[0].id == "RewardedPlacement")
        self.assertIn("rv_lucky_wheel_spin", {node.value for node in ast.walk(rewarded) if isinstance(node, ast.Constant)})

    def test_054_sql_is_additive_nullable_one_time_and_preserves_old_placements(self):
        sql = (ROOT / "sql" / "054_v202_rewarded_lucky_wheel.sql").read_text(encoding="utf-8")
        old = (ROOT / "sql" / "053_v201_lucky_wheel.sql").read_text(encoding="utf-8")
        self.assertIn("ADD COLUMN IF NOT EXISTS ad_event_id TEXT;", sql)
        self.assertIn("UNIQUE (ad_event_id)", sql)
        self.assertIn("FOREIGN KEY (ad_event_id) REFERENCES rewarded_ad_events(ad_event_id)", sql)
        self.assertIn("ADD COLUMN IF NOT EXISTS lucky_wheel_rewarded_ad_required BOOLEAN NOT NULL DEFAULT TRUE", sql)
        self.assertIn("DROP CONSTRAINT IF EXISTS rewarded_ad_events_placement_id_check", sql)
        self.assertIn("'rv_lucky_wheel_spin'", sql)
        for name in ["rv_episode_pass", "rv_claim_reward", "rv_double_reward", "rv_episode_reward_double",
                     "rv_chest_task", "rv_signin_double", "rv_release_boost", "rv_random_chest_open",
                     "rv_episode_reward_boost", "rv_welcome_bonus", "rv_checkin_complete",
                     "rv_episode_rewards_claim", "rv_crown_upgrade", "rv_episode_task_claim"]:
            self.assertIn(f"'{name}'", sql)
        self.assertNotIn("ad_event_id", old)
        self.assertNotIn("DELETE FROM", sql)
        self.assertNotIn("UPDATE lucky_wheel_spins", sql)
        self.assertNotIn("DROP TABLE", sql)
        self.assertIn("BEGIN;", sql)
        self.assertIn("COMMIT;", sql)

    def test_runtime_migration_order_skips_applied_053_and_054_on_restarts(self):
        tree = ast.parse((ROOT / "app" / "migrations.py").read_text(encoding="utf-8-sig"))
        method = next(node for node in tree.body if isinstance(node, ast.FunctionDef) and node.name == "apply_runtime_migrations")
        calls = []
        applied = set()
        class FakeCursor:
            def __enter__(self):
                return self
            def __exit__(self, *args):
                pass
            def execute(self, sql, params=()):
                calls.append((sql, params))
                self.result = None
                if sql.startswith("SELECT 1 FROM schema_migrations"):
                    self.result = (1,) if params[0] in applied else None
                elif "INSERT INTO schema_migrations (version) VALUES (%s)" in sql:
                    applied.add(params[0])
            def fetchone(self):
                return self.result
        class FakeConnection:
            def __enter__(self):
                return self
            def __exit__(self, *args):
                pass
            def cursor(self):
                return FakeCursor()
        namespace = {"Path": Path, "__file__": str(ROOT / "app" / "migrations.py"),
                     "psycopg": SimpleNamespace(connect=lambda *args, **kwargs: FakeConnection())}
        module = ast.Module(body=[ast.ImportFrom(module="__future__", names=[ast.alias(name="annotations")], level=0), method], type_ignores=[])
        exec(compile(ast.fix_missing_locations(module), "production-migration-ast", "exec"), namespace)
        run = namespace["apply_runtime_migrations"]
        settings = SimpleNamespace(database_url="unused-memory-db")
        run(settings)
        added = [params[0] for sql, params in calls if "INSERT INTO schema_migrations (version) VALUES (%s)" in sql]
        self.assertEqual(added[-2:], ["053_v201_lucky_wheel", "054_v202_rewarded_lucky_wheel"])
        self.assertTrue(any("ADD COLUMN IF NOT EXISTS ad_event_id TEXT;" in sql for sql, _ in calls))
        calls.clear()
        run(settings)
        self.assertFalse(any("ADD COLUMN IF NOT EXISTS" in sql for sql, _ in calls))
        applied.remove("054_v202_rewarded_lucky_wheel")
        calls.clear()
        run(settings)
        self.assertFalse(any("CREATE TABLE IF NOT EXISTS lucky_wheel_spins" in sql for sql, _ in calls))
        self.assertTrue(any("ADD COLUMN IF NOT EXISTS ad_event_id TEXT;" in sql for sql, _ in calls))


if __name__ == "__main__":
    unittest.main(verbosity=2)
