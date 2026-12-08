# 1단계 작업 지시서 — visionventory-wms 에 `/api/agent/*` 에이전트 API 층

> 작업 폴더: `C:\Users\김혜정\OneDrive\문서\projects\visionventory-wms` (GitHub tukcommerce/visionventory-wms, main = origin/main 8affab2, 작업 트리 클린)
> 이 파일을 그 폴더에서 새 세션을 열고 그대로 붙여 넣으면 된다. 설계 근거: `docs/vvf-wms-agent-design.md` v0.2.

## 배경
오픈소스 안드로이드 AI 비서 "김치닷"을 포크해 VVF 창고 현장 작업자용 "VVF WMS 에이전트" 앱을 만든다. 앱은 `C:\Users\Public\dev\kimchidot`(브랜치 `wms-agent`), 0단계(포크 정리)는 2026-12-09 완료·커밋(1ab6fde).

사용자 결정: 아키텍처 = A안(앱은 Supabase 에 직접 붙지 않고 WMS 의 `/api/agent/*` 만 부른다). 비즈니스 규칙(재고 가감·상태 전이)은 서버 한 곳에만. 커머스 OS(주문 수집·송장 출력)도 MVP 포함.

저장소 현황: Next.js 16.2.1 + React 19 + Supabase(`@supabase/ssr`, `supabase-js`) + Google Vision OCR, Vercel(wms.visionventory.com). 인증 Supabase Auth 이메일/비번, `profiles.role` = admin|staff, `profiles.warehouse_id`. 테이블: warehouses, profiles, products, inventory, bins, asns, asn_items, scan_logs, orders, order_items, packing_verifications, notifications(타입 `src/types/database.ts`). 서버 API 3개뿐(`src/app/api/scan`, `api/search`, `api/naver/sync-orders`). 업무 로직은 브라우저 페이지(`src/app/(main)/**/page.tsx`)에서 `supabase.from().update()` 직접 호출. SQL 마이그레이션·RLS·RPC 없음. 재고 수량을 움직이는 코드가 어디에도 없다. 주문 수집은 네이버만(`src/lib/naver-commerce.ts`). `.env.local`·`sa-key.json` 은 gitignore 됨 — 절대 커밋·출력 금지.

## 할 일
먼저 `C:\Users\Public\dev\kimchidot\docs\vvf-wms-agent-design.md`(3절 도구↔API 표, 4절 1단계, 5절 리스크 1)와 `src/types/database.ts`, `src/app/(main)/asn/[id]/page.tsx`·`pick/[id]/page.tsx`·`packing/page.tsx`·`scan/page.tsx` 의 기존 쓰기 로직을 읽는다. main 에서 새 브랜치 `agent-api` 를 만들어 작업하고 main 은 건드리지 않는다.

1. `src/app/api/agent/_lib/` 공통 모듈: `Authorization: Bearer <supabase access token>` 검증 → user → profiles 에서 role·warehouse_id 를 읽어 모든 쿼리에 강제(요청 본문의 warehouse_id 무시). 인증 실패 401, 타 창고 자원 403/404. 응답 `{ ok, data } | { ok:false, error }`. 입력은 zod 검증(의존성 추가).
2. 읽기 6개: `GET /api/agent/stock?sku=&location=&q=`, `GET /api/agent/asns?status=&date=`, `GET /api/agent/picks?assignee=me`, `GET /api/agent/notifications?unread=1`, `GET /api/agent/report?date=`(입고·피킹·출고 건수/수량), `GET /api/agent/me`.
3. 쓰기 3개: `POST /api/agent/receive` {asn_item_id, qty, location, lot?, expiry?}, `POST /api/agent/pick` {order_item_id, qty}, `POST /api/agent/ship` {order_id, tracking?}. 기존 웹 쓰기(asn_items.received_qty, scan_logs, order_items.picked_qty, orders.status 전이, packing_verifications)를 재현하고 **재고 가감 규칙**을 더한다. 규칙은 `docs/inventory-rules.md` 로 먼저 문서화: 입고 확정 → inventory.onhand_stock +qty(해당 bin), 피킹 확정 → pick_stock 이동, 출고 확정 → onhand 차감. 칸 이름은 `database.ts` 에서 확인, 애매하면 "결정 필요" 표시 + 보수적 구현. 상태 전이는 pending→picking→packing→shipped 만, 역행·건너뛰기 409.
4. 커머스 OS 2개: `POST /api/agent/orders/sync` {channel} — channel=naver 만(기존 로직 재사용), 그 외 501. `POST /api/agent/shipments/label` {order_id} — 택배사 계약 전이므로 송장번호 없이 라벨 데이터(수취인·주소·품목·주문번호·바코드 문자열) JSON 반환, 택배사 어댑터 인터페이스 `src/lib/carriers/types.ts` 만 정의.
5. 모든 쓰기는 신규 `agent_audit`(id, user_id, warehouse_id, action, target_table, target_id, payload jsonb, created_at)에 기록. SQL 은 `supabase/migrations/<timestamp>_agent_audit.sql`. **운영 Supabase 에 직접 적용 금지**, 적용 명령만 머리말에.
6. 테스트(vitest, Supabase 모킹): 엔드포인트마다 토큰 없음→401, 타 창고→403/404, 정상 3케이스. `npm run lint`, `npx tsc --noEmit`, 테스트 전부 통과. 마지막 보고에 테스트 수·실패 0·tsc 종료 코드를 숫자로.
7. `docs/agent-api.md` 에 11개 엔드포인트 요청/응답 예시(앱 2단계는 이 문서만 보고 클라이언트를 짠다).

하지 말 것: main 커밋, 기존 웹 페이지 동작 변경, 비밀 값 출력, 운영 DB 스키마 변경 실행, 푸시·PR(지시 전까지 로컬 커밋까지만). 사용자 결정이 필요한 것은 보수적 기본값 + `docs/inventory-rules.md` "결정 필요" 절.

완료 기준: 브랜치 `agent-api` 커밋, 엔드포인트 11개 + 공통 모듈 + 마이그레이션 SQL + 문서 2개, lint/tsc/테스트 통과 증거.
