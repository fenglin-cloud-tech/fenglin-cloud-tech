| 场景 | VU | 改前 P95 | 改后 P95 | 变化 | 改前 RPS | 改后 RPS |
| --- | --- | --- | --- | --- | --- | --- |
| approve | 50 | 65.3 ms | 68.4 ms | +4.7% | 1083.7 | 1029.1 |
| bi | 10 | 1076.1 ms | 842.7 ms | -21.7% | 15.4 | 19.4 |
| bi | 50 | 7795.1 ms | 60000.9 ms | +669.7% | 9.8 | 0.9 |
| fin | 10 | 210.6 ms | 152.7 ms | -27.5% | 117.0 | 150.1 |
| fin | 50 | 655.8 ms | 580.3 ms | -11.5% | 126.4 | 146.9 |
| hcm | 10 | 87.5 ms | 80.6 ms | -7.9% | 169.5 | 210.9 |
| hcm | 50 | 428.5 ms | 333.4 ms | -22.2% | 163.5 | 215.8 |
| mom-mrp | 2 | 1665.4 ms | 1375.5 ms | -17.4% | 1.3 | 1.5 |
| read-mix | 10 | 694.0 ms | 184.8 ms | -73.4% | 34.9 | 109.9 |
| read-mix | 50 | 4013.8 ms | 1037.9 ms | -74.1% | 38.1 | 115.6 |
| workbench | 10 | 238.7 ms | 144.9 ms | -39.3% | 64.6 | 113.4 |
| workbench | 50 | 1151.6 ms | 654.3 ms | -43.2% | 64.6 | 113.3 |

### 接口级（同档位 P95）

| 场景 | VU | 接口 | 改前 | 改后 | 变化 |
| --- | --- | --- | --- | --- | --- |
| approve | 50 | `workbench:approve` | 65.3 ms | 68.4 ms | +4.7% |
| bi | 10 | `bi:dashboard-refresh` | 1106.9 ms | 864.1 ms | -21.9% |
| bi | 10 | `bi:dataset-query` | 453.3 ms | 425.9 ms | -6.0% |
| bi | 50 | `bi:dashboard-refresh` | 7991.9 ms | 60000.9 ms | +650.8% |
| bi | 50 | `bi:dataset-query` | 2896.6 ms | 60000.9 ms | +1971.4% |
| fin | 10 | `fin:ledger` | 245.8 ms | 177.2 ms | -27.9% |
| fin | 10 | `fin:balance-sheet` | 245.2 ms | 176.7 ms | -27.9% |
| fin | 10 | `fin:vouchers` | 73.6 ms | 66.7 ms | -9.4% |
| fin | 50 | `fin:vouchers` | 683.0 ms | 606.7 ms | -11.2% |
| fin | 50 | `fin:ledger` | 355.1 ms | 290.6 ms | -18.2% |
| fin | 50 | `fin:balance-sheet` | 354.9 ms | 294.3 ms | -17.1% |
| hcm | 10 | `hcm:employees` | 90.3 ms | 84.4 ms | -6.5% |
| hcm | 10 | `hcm:directory` | 67.7 ms | 54.1 ms | -20.1% |
| hcm | 50 | `hcm:employees` | 434.1 ms | 337.7 ms | -22.2% |
| hcm | 50 | `hcm:directory` | 410.6 ms | 323.5 ms | -21.2% |
| mom-mrp | 2 | `mom:mrp-run` | 1665.4 ms | 1375.5 ms | -17.4% |
| read-mix | 10 | `workbench:todos` | 1160.0 ms | 247.9 ms | -78.6% |
| read-mix | 10 | `workbench:summary` | 633.6 ms | 193.8 ms | -69.4% |
| read-mix | 10 | `workbench:messages` | 390.9 ms | 132.2 ms | -66.2% |
| read-mix | 10 | `fin:balance-sheet` | 369.9 ms | 210.5 ms | -43.1% |
| read-mix | 10 | `bi:dataset-query` | 270.9 ms | 209.0 ms | -22.8% |
| read-mix | 10 | `hcm:employees` | 183.7 ms | 132.6 ms | -27.8% |
| read-mix | 10 | `fin:vouchers` | 121.9 ms | 89.5 ms | -26.6% |
| read-mix | 10 | `scm:stocks` | 102.6 ms | 88.7 ms | -13.5% |
| read-mix | 10 | `scm:stock-movements` | 84.1 ms | 72.8 ms | -13.4% |
| read-mix | 10 | `ai:churn` | 50.9 ms | 45.6 ms | -10.4% |
| read-mix | 50 | `workbench:summary` | 4799.3 ms | 1221.1 ms | -74.6% |
| read-mix | 50 | `workbench:todos` | 4059.8 ms | 1104.3 ms | -72.8% |
| read-mix | 50 | `workbench:messages` | 2992.3 ms | 809.5 ms | -72.9% |
| read-mix | 50 | `fin:balance-sheet` | 519.6 ms | 573.6 ms | +10.4% |
| read-mix | 50 | `bi:dataset-query` | 370.7 ms | 750.3 ms | +102.4% |
| read-mix | 50 | `hcm:employees` | 239.1 ms | 339.2 ms | +41.9% |
| read-mix | 50 | `fin:vouchers` | 183.8 ms | 273.8 ms | +49.0% |
| read-mix | 50 | `scm:stocks` | 139.9 ms | 223.0 ms | +59.4% |
| read-mix | 50 | `scm:stock-movements` | 112.6 ms | 182.7 ms | +62.3% |
| read-mix | 50 | `ai:churn` | 55.6 ms | 82.4 ms | +48.2% |
| workbench | 10 | `workbench:summary` | 254.0 ms | 142.2 ms | -44.0% |
| workbench | 10 | `workbench:todos` | 222.4 ms | 157.8 ms | -29.0% |
| workbench | 10 | `workbench:messages` | 155.0 ms | 82.7 ms | -46.6% |
| workbench | 50 | `workbench:summary` | 1257.7 ms | 700.2 ms | -44.3% |
| workbench | 50 | `workbench:todos` | 950.6 ms | 615.8 ms | -35.2% |
| workbench | 50 | `workbench:messages` | 765.2 ms | 462.6 ms | -39.5% |
