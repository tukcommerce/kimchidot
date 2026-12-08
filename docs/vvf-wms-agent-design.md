# 김치닷 → VVF WMS 에이전트 전환 설계안 (v0.2)

> **2026-12-09 결정(사용자)**: 아키텍처 = **A안(WMS에 `/api/agent/*` 층 신설)**. 커머스 OS(주문 수집·송장 출력)도 **MVP에 포함**(서버 1단계 범위로). 0단계(포크 정리) 착수 → 완료 상태는 4절 참고.

작성 2026-12-08 · 대상: 현장 작업자, 일반 안드로이드폰 · 연결 대상: visionventory-wms (wms.visionventory.com)

## 0. 한 줄 결론

김치닷의 AI 엔진·도구 규격·바코드 스캔은 그대로 쓰고, **WMS 도구 묶음을 추가**하면 된다.
단, 현재 WMS에는 "에이전트가 부를 API"가 사실상 없다(아래 1절). 그래서 **WMS 쪽에 얇은 에이전트 API 층을 먼저 만들고**,
앱은 그 API만 부르는 구조를 권장한다.

## 1. 확인된 현황 (사실)

### 1-1. visionventory-wms (OneDrive 사본 = GitHub `tukcommerce/visionventory-wms` main, 마지막 커밋 2026-03-23)

| 항목 | 내용 |
|---|---|
| 스택 | Next.js 16 + Supabase(`gylsfyyrqiozlrrnrpmm`, us-west-1) + Google Vision OCR, Vercel 배포 |
| 인증 | Supabase Auth(이메일/비번), `profiles.role` = admin / staff, `profiles.warehouse_id` |
| 테이블 | warehouses, profiles, products, inventory, bins, asns, asn_items, scan_logs, orders, order_items, packing_verifications, notifications |
| 서버 API | **3개뿐**: `POST /api/scan`(OCR), `GET /api/search?q=`(통합검색), `POST /api/naver/sync-orders`(네이버 주문 수집) |
| 업무 로직 위치 | **브라우저 페이지 안**(`supabase.from().update()` 직접 호출). 서버 액션·RPC·DB 함수 없음 |

### 1-2. 현재 쓰기 로직이 하는 일 (그대로 따라야 웹과 숫자가 맞음)

| 업무 | 웹이 실제로 쓰는 것 | 빠진 것 |
|---|---|---|
| 입고(ASN 생성) | `asns` insert + `asn_items` insert | — |
| 입고 스캔 | `products` upsert(warehouse_id, sku) + `scan_logs` insert | **inventory 증가 없음**, asn_items.received_qty 갱신 없음 |
| 피킹 | `orders.status`: pending→picking→packing, `order_items.picked_qty` | **inventory 차감 없음** |
| 포장/출고 | `packing_verifications` insert, `orders.status`→shipped | 송장 번호·택배사 연동 없음 |
| 주문 수집 | 네이버 스마트스토어만 | 쿠팡·카페24 등 없음, 송장 출력 없음 |

→ 재고 수량(`inventory.onhand_stock` 등)을 실제로 움직이는 코드가 **어디에도 없다**. 에이전트가 "재고 몇 개?"에 답하려면 이 부분을 먼저 정의해야 한다.

### 1-3. 김치닷 쪽 (C:\Users\Public\dev\kimchidot)

| 부분 | 파일 | 전환 시 |
|---|---|---|
| 도구 규격 | `tools/AgentTool.kt` (이름·JSON 스키마·실행) | 그대로 |
| 도구 등록 | `tools/ToolRegistry.kt` | WMS 도구 한 줄씩 추가 |
| 도구 라우팅 | `tools/ToolRouter.kt` (낱말→도구 그룹) | "입고/피킹/재고/로케이션/출고/송장" 그룹 추가 |
| 지시문 | `AgentPrompt.kt` | WMS 블록 추가(기존 CORE 유지) |
| 확인 카드 | `propose_action`, `ask_choices` | 쓰기 도구 실행 전 확인에 재사용 |
| 바코드 | ML Kit `barcode-scanning` 이미 포함 | 스캔 도구로 활용 |
| HTTP | OkHttp 이미 포함 | WMS API 클라이언트 |

## 2. 아키텍처 (권장안 A)

```
[폰: 김치닷-WMS]                         [Vercel: visionventory-wms]            [Supabase]
 Agent.kt ── WMS 도구(Kotlin) ── OkHttp ──▶ /api/agent/*  (Next route handlers) ──▶ 테이블
                                            · Supabase Auth JWT 검증
                                            · warehouse_id 강제(profiles)
                                            · 재고 가감 규칙을 서버에서 한 번만 정의
 웹 화면도 점진적으로 같은 /api/agent/* 를 쓰도록 이전
```

- 앱은 Supabase에 직접 붙지 않는다. 비즈니스 규칙(재고 가감, 상태 전이)은 서버에 한 곳만 둔다 → 웹·앱 숫자가 갈라지지 않음.
- 인증: 앱에서 Supabase 이메일/비번 로그인 → access token → `Authorization: Bearer` 로 API 호출. 토큰은 Android Keystore 암호화 저장(김치닷 `Prefs`/`OAuthManager` 패턴 재사용).
- 서버 주소·키는 앱 설정 화면에서 입력. 코드에 넣지 않음.

대안 B(앱이 Supabase PostgREST에 직접 접근): 서버 작업이 없어 빠르지만, 재고 로직을 Kotlin에 따로 써야 하고 RLS 정책이 없는 현 상태에선 anon key + 사용자 JWT만으로 모든 테이블이 열린다. **비권장.**

## 3. 도구 ↔ API 매핑 (MVP)

| # | 도구 (Kotlin) | 사용자 말 예 | API | 읽기/쓰기 | 확인 카드 |
|---|---|---|---|---|---|
| 1 | `wms_stock_lookup` | "SKU 1234 재고 몇 개?" / "A-03 선반에 뭐 있어?" | `GET /api/agent/stock?sku=&location=&q=` | R | 없음 |
| 2 | `wms_scan_barcode` | "스캔할게" | (기기) ML Kit → sku/barcode 반환 → 1번 자동 호출 | R | 없음 |
| 3 | `wms_asn_list` | "오늘 입고 예정 뭐야" | `GET /api/agent/asns?status=pending&date=` | R | 없음 |
| 4 | `wms_receive` | "이거 20개 입고, B-02에" | `POST /api/agent/receive` {asn_item_id, qty, location, lot?, expiry?} → asn_items.received_qty, inventory +qty, scan_logs | **W** | **필수** |
| 5 | `wms_pick_list` | "내 피킹 뭐 있어" | `GET /api/agent/picks?assignee=me` | R | 없음 |
| 6 | `wms_pick_confirm` | "이 품목 3개 집었어" | `POST /api/agent/pick` {order_item_id, qty} → picked_qty, inventory pick_stock | **W** | 수량 불일치 때만 |
| 7 | `wms_order_ship` | "이 주문 출고 완료" | `POST /api/agent/ship` {order_id, tracking?} → packing_verifications, status shipped | **W** | **필수** |
| 8 | `wms_alerts` | "오늘 알림 뭐 있어" | `GET /api/agent/notifications?unread=1` | R | 없음 |
| 9 | `wms_daily_report` | "오늘 처리량 요약" | `GET /api/agent/report?date=` | R | 없음 |

쓰기 도구 공통 규칙: 서버가 `warehouse_id`를 토큰의 profiles에서 가져와 강제. 요청 본문의 warehouse_id는 무시. 모든 쓰기는 `agent_audit`(신규 테이블)에 who/when/what 기록.

### "커머스 OS" 기능 — MVP 포함(사용자 결정, 권장은 보류였음)
- 주문 수집(쿠팡·카페24·Shopify 등): 지금은 네이버만(`/api/naver/sync-orders`). 채널별 API 연동은 WMS 서버 작업이 본체 → 1단계에 `POST /api/agent/orders/sync` (channel 지정) 추가, 채널 어댑터는 서버에 하나씩.
- 송장 출력: 택배사 API(CJ·한진·롯데 등) 계약·연동이 선행 조건. 서버에 `POST /api/agent/shipments/label` (주문 → 송장번호·라벨 PDF/ZPL). 앱은 "송장 발행 요청 → 번호 받기 → 블루투스/네트워크 프린터 전송"만 담당.
→ 둘 다 **WMS 서버 과제**이고 폰 에이전트는 호출부만 얹는다. MVP에 넣기로 했으므로 1단계 산출물에 포함하되, 택배사 계약이 없으면 송장은 "번호 발급 없이 라벨만"으로 1차 출시.

## 4. 단계

| 단계 | 산출물 | 작업 위치 | 완료 기준 |
|---|---|---|---|
| 0. 포크 정리 **(2026-12-09 완료, 브랜치 `wms-agent`)** | applicationId `com.visionventory.wmsagent`(네임스페이스는 유지), 앱 이름 "VVF WMS 에이전트", 자동 업데이트(gimchi.app)·설치 권한 제거, 원저자 서버(relay/kskill/data.gimchi.app) 주소를 `Hosts.kt` ← `local.properties`(`wms.relayUrl/kskillUrl/dataUrl/siteUrl/supportEmail`, 기본 빈칸=기능 꺼짐)로 치환, NewPipe(GPL) 제거(스텁만), NOTICE에 포크 고지 | kimchidot | 빌드 성공 + 코드에 gimchi.app 호출 0건 (남은 일: 런처 아이콘·로고 교체 — 원저작자 상표) |
| 1. 서버 API | `/api/agent/*` 9개 + 커머스 OS 2개(`orders/sync`, `shipments/label`) + `agent_audit` 테이블 + 재고 가감 규칙 문서 | visionventory-wms | 각 엔드포인트 테스트(인증 실패/타 창고 차단/정상) 통과 |
| 2. 읽기 도구 **(2026-12-09 앱 쪽 구현, 서버 1단계 완료 뒤 폰 검증)** | 1·3·5·8·9 를 도구 하나 `wms_lookup`(kind=stock·asns·picks·alerts·report·me)로 묶음(AI 에 보낼 수 있는 도구가 128개까지라 갈래마다 도구를 못 만듦) + `tools/wms/WmsApi.kt`(토큰 보관·갱신, `/api/agent/auth/login·refresh` 사용) + 설정 > WMS 연결 화면 + ToolRouter 그룹 + AgentPrompt 블록. 2번 바코드 스캔은 보류 | kimchidot | 단위 테스트 + 폰에서 5개 시나리오 |
| 3. 쓰기 도구 **(2026-12-09 앱 쪽 구현)** | 4·6·7 을 같은 도구 `wms` 의 op=receive·pick·ship 으로(도구 128개 한도 때문에 조회 도구와 합침, 이름 `wms_lookup`→`wms`). 쓰기는 승인 카드(`cards/WmsCard`, confirm=true 라 끝까지 모드도 자동 실행 안 함)를 내고 사용자가 누를 때만 서버 POST. pick 은 remaining=qty 일 때만 바로. 서버에 멱등 키가 없어 카드는 busy 로 한 번만 눌리고, 실패(4xx·연결)는 버튼을 되살려 다시 누를 수 있게 | kimchidot | 웹 화면 숫자와 일치 확인(서버 배포 뒤 폰에서) |
| 4. 현장 검증 | 작업자 1~2명, 1주 | VVF 창고 | 오류 로그·피드백 반영 |

## 5. 리스크 / 결정 필요

1. **재고 로직 정의** — 현재 웹에 없음. 입고·피킹·출고 때 `inventory`의 어느 칸(onhand/asn/pick/picked)을 어떻게 움직일지 1단계에서 확정해야 함. 이게 정해지지 않으면 "재고 몇 개?" 답이 틀린다.
2. **WMS 저장소 2곳** — Documents 사본은 3월 초 프로토타입(쓰지 않음), OneDrive 사본이 실제(GitHub main과 동일). 작업은 OneDrive 사본 또는 새 clone에서.
3. **Play 프로텍트** — 김치닷 생활 기능(문자·통화기록·알림 읽기)을 유지하면 사이드로드 시 악성 경고가 계속 뜬다. 작업자 폰 배포가 번거로워짐. 내부 배포(APK 직접) vs 생활 기능 축소 중 선택.
4. **RLS 부재** — Supabase에 행 수준 보안이 안 보임. 권장안 A면 서버가 막아주지만, 장기적으로 RLS 추가 권장.
5. **라이선스** — Apache-2.0(앱) 유지·NOTICE 보존. NewPipe(GPLv3) 제거 필수.
