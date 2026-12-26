---
name: litigation_fee_calculator
displayName: 民事诉讼案件受理费计算器
description: 根据国务院《诉讼费用交纳办法》第十三条，依据民事财产案件一审起诉标的额，自动匹配累进费率阶梯并计算应向法院预交的受理费及减半收取金额。
scriptType: PYTHON
inputSchema: |
  {
    "type": "object",
    "properties": {
      "claimAmount": {
        "type": "number",
        "description": "案件争议标的额/诉讼请求金额（元），例如 150000 代表 15 万元"
      }
    },
    "required": ["claimAmount"]
  }
---

params = json.loads(arguments) if arguments and arguments.strip() else {}
claim_amount = float(params.get("claimAmount", 0))

if claim_amount <= 0:
    print("诉讼标的额必须大于 0 元。")
    sys.exit(0)

# 《诉讼费用交纳办法》第十三条财产案件累进费率
if claim_amount <= 10000:
    fee = 50.0
    formula = "不超过 1 万元，按件固定交纳 50 元"
elif claim_amount <= 100000:
    fee = claim_amount * 0.025 - 200.0
    formula = "1万～10万元部分：标的额 × 2.5% - 200 元"
elif claim_amount <= 200000:
    fee = claim_amount * 0.02 + 300.0
    formula = "10万～20万元部分：标的额 × 2.0% + 300 元"
elif claim_amount <= 500000:
    fee = claim_amount * 0.015 + 1300.0
    formula = "20万～50万元部分：标的额 × 1.5% + 1300 元"
elif claim_amount <= 1000000:
    fee = claim_amount * 0.01 + 3800.0
    formula = "50万～100万元部分：标的额 × 1.0% + 3800 元"
else:
    fee = claim_amount * 0.005 + 8800.0
    formula = "100万元以上部分：标的额 × 0.5% + 8800 元"

print(f"【诉讼费核算结果】\n- 标的额: {claim_amount:,.2f} 元\n- 计费依据: {formula}\n- 一审受理费: {fee:,.2f} 元\n- 适用简易程序/调解减半: {fee / 2:,.2f} 元")
