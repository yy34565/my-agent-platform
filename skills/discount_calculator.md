---
name: discount_calculator
displayName: 商品满减折扣计算器
description: 根据商品原价、折扣率和满减门槛计算实付金额与优惠总额。参数：originalPrice 原价、discountRate 折扣（8.5 表示 8.5 折）、fullReductionThreshold 满减门槛、fullReductionAmount 满减金额
scriptType: PYTHON
inputSchema: |
  {
    "type": "object",
    "properties": {
      "originalPrice": {"type": "number", "description": "商品原价，单位元"},
      "discountRate": {"type": "number", "description": "折扣率，如 8.5 表示 8.5 折"},
      "fullReductionThreshold": {"type": "number", "description": "满减门槛，单位元"},
      "fullReductionAmount": {"type": "number", "description": "达到门槛后减免金额，单位元"}
    },
    "required": ["originalPrice", "discountRate"]
  }
---
import json

params = json.loads(arguments) if arguments else {}
price = float(params.get("originalPrice", 0))
rate = float(params.get("discountRate", 10))
threshold = float(params.get("fullReductionThreshold", 0))
reduction = float(params.get("fullReductionAmount", 0))

discounted = price * rate / 10.0
saved = price - discounted
if threshold > 0 and discounted >= threshold:
    final = discounted - reduction
    saved += reduction
    note = "已触发满减"
else:
    final = discounted
    note = "未触发满减"

print(f"原价 {price:.2f} 元，{rate:g} 折后 {discounted:.2f} 元，{note}，实付 {final:.2f} 元，共优惠 {saved:.2f} 元")
