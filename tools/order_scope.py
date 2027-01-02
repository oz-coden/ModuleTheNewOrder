"""Count one target from base materials, including surplus and fixed yields.
Run after tech_tree.py. This excludes plant construction, power and fluid preparation.
"""
from collections import Counter
import tech_tree

def expand(book, target):
    jobs, surplus, raw, fluids = Counter(), Counter(), Counter(), Counter()

    def consume(key, amount, path):
        if key in path:
            raise ValueError("Cycle at " + key)
        available = min(surplus[key], amount)
        surplus[key] -= available
        amount -= available
        if amount == 0:
            return
        if key not in book:
            raw[key] += amount
            return
        recipe = book[key]
        batches = (amount + recipe["n"] - 1) // recipe["n"]
        jobs[key] += batches
        for part, count in recipe["inputs"].items():
            consume(part, count * batches, path + (key,))
        for liquid, count in recipe.get("fluid", {}).items():
            fluids[liquid] += count * batches
        surplus[key] += batches * recipe["n"] - amount

    consume(target, 1, ())
    return jobs, raw, fluids

if __name__ == "__main__":
    parts = {row[0] for row in tech_tree.rows}
    book = tech_tree.chart()
    for target in ("t1_power_cell", "tier_7_kit"):
        jobs, raw, fluids = expand(book, target)
        by_machine = Counter()
        for key, amount in jobs.items():
            by_machine[book[key]["kind"]] += amount
        print(target, len(jobs), "recipes,", len(parts.intersection(jobs)), "parts,", sum(jobs.values()), "batches")
        print(dict(by_machine), dict(raw), dict(fluids))
