---
name: datetime_provider
displayName: 实时系统时间与日期服务
description: 获取服务器当前的实时日期时间、星期几，解决大模型缺乏时间感知、无法准确回答“今天”“明天”“下周几”等时效性问题的痛点。
scriptType: PYTHON
inputSchema: |
  {
    "type": "object",
    "properties": {
      "timezone": {
        "type": "string",
        "description": "可选，目标时区标识，默认使用服务器本地时区",
        "default": "Asia/Shanghai"
      }
    }
  }
---

from datetime import datetime

weekday_map = ["星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"]
now = datetime.now()
formatted = now.strftime("%Y-%m-%d %H:%M:%S")
weekday = weekday_map[now.weekday()]

print(f"【实时系统时间】\n- 当前日期与时间: {formatted}\n- 星期: {weekday}")
