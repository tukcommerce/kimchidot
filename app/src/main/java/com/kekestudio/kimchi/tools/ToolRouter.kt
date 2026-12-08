package com.kekestudio.kimchi.tools

/**
 * 부탁에 맞는 도구만 골라 AI 에 보낸다(2026-11-14: 도구 128개 설명 7만 3천 자를 매번 통째로 보내 첫 답이 20초 넘게 걸렸다).
 * 늘 넣는 것(CORE) + 부탁 글의 낱말로 고른 분야. 고른 것에 없는 도구가 필요하면 AI 가 more_tools 를 부르고, 그러면 다음부터 전부 연다.
 */
object ToolRouter {
    /** 어떤 부탁에도 넣는 도구: 카드 내기·묻기·기억·찾아보기·브라우저 기본·예약·위치·공공 자료 */
    val CORE = setOf("show_info", "ask_choices", "propose_action", "memory_list", "memory_save", "web_search", "web_read",
        "browser_open", "browser_read", "browser_click", "browser_type", "browser_scroll", "browser_back", "ask_user_help",
        "schedule_task", "task_add", "where_am_i", "data_lookup", "k_skill", "taste_get", "calendar_list", "show_links")

    /** 분야: 낱말 무늬 → 도구 이름 */
    private val GROUPS: List<Pair<Regex, Set<String>>> = listOf(
        Regex("google.?drive|google.?tasks|구글.?드라이브|구글.?태스크|구글.?할.?일|gmail|지메일|메일|이메일|구글.?[캘칼]린더|google.?calendar|받은편지함|メール|郵件|邮件|カレンダー", RegexOption.IGNORE_CASE) to setOf("site_connect"),
        Regex("買|買い|安く|最安|クーパン|價格|購物|買える|買う|买|购买|价格|多少钱|最低价|便宜|购物|购物车|下单|商品|网购|折扣|优惠券|二手|buy|price|cheap|shop|cart|order|coupon|사 ?줘|사고|구매|쇼핑|최저가|가격|얼마|쿠팡|네이버 ?쇼핑|장바구니|담아|주문|옷|신발|사이즈|중고|당근|후기|리뷰|할인|쿠폰|재입고|품절|상품|물건|다이소|올리브영|컬리|11번가|G마켓|지마켓|옥션|SSG|쓱|무신사|지그재그|에이블리|29CM|다나와|에누리|테무|알리|이마트|오늘의집", RegexOption.IGNORE_CASE) to
            setOf("show_products", "browser_products", "search_all_malls", "compare_sellers", "price_watch", "price_watch_list", "shop_profile", "similar_clothes", "daangn_search", "show_reviews", "style_learn", "taste_note", "site_connect"),
        Regex("快递|包裹|物流|运单|parcel|package|delivery|tracking|택배|배송|송장|도착", RegexOption.IGNORE_CASE) to setOf("parcel_track", "delivery_orders", "show_deliveries"),
        Regex("近く|地図|薬局|小児科|病院|藥局|地圖|pharmacies|附近|周边|好吃|餐厅|饭店|咖啡|吃饭|午饭|晚饭|药店|医院|诊所|加油站|停车|酒店|住宿|美发|超市|便利店|中餐|nearby|restaurant|cafe|food|pharmacy|hospital|clinic|hotel|맛집|카페|식당|술집|밥|점심|저녁|근처|가까운|어디|갈 ?만|가볼|놀|데이트|약국|병원|의원|주유|주차|화장실|숙소|호텔|가게|미용실|헬스|마트|편의점", RegexOption.IGNORE_CASE) to
            setOf("map_places", "show_places", "show_map", "route_find", "medical_find", "reserve_by_text", "taste_note", "weather"),
        Regex("地下鉄|電車|行き方|捷運|路線|怎麼走|怎么去|路线|地铁|公交|公交车|巴士|火车|高铁|出租车|机场|航班|飞机|末班车|首班车|交通|route|subway|bus|train|taxi|airport|flight|길|가는 ?법|우리 ?집|집은|회사는|집 ?주소|회사 ?주소|정류장|언제 ?와|어떻게 ?가|버스|지하철|기차|KTX|SRT|고속버스|시외버스|택시|공항|비행기|항공|출발|도착|막차|첫차|교통", RegexOption.IGNORE_CASE) to
            setOf("route_find", "transit", "bus_book", "train_open", "show_map", "map_places", "show_places", "phone_more"),
        Regex("预约|预订|订票|订位|门票|空位|book|booking|reserve|reservation|ticket|예약|예매|티켓|자리|빈자리", RegexOption.IGNORE_CASE) to setOf("reserve_by_text", "map_places", "show_places", "price_watch", "train_open", "bus_book", "movie_book", "site_connect"),
        Regex("簡訊|短訊|メッセージ|短信|消息|回复|发给|联系|微信|kakao|text|message|sms|reply|문자|메시지|답장|보내 ?줘|연락|카톡|카카오톡|슬랙|디스코드|인스타|DM", RegexOption.IGNORE_CASE) to
            setOf("sms_read", "sms_later", "sms_bulk", "kakao_read", "messenger_read", "contacts_search", "contacts_list", "number_check", "style_learn"),
        Regex("电话|打给|通话|未接|号码|骚扰电话|诈骗|call|phone|spam|전화|통화|걸어|받아|받게|안 ?받으면|대신 ?받|응답원|놓친|번호|스팸", RegexOption.IGNORE_CASE) to setOf("ai_call_now", "ai_call_result", "answer_mode", "contacts_search", "contacts_list", "number_check", "phone_more", "sms_read"),
        Regex("朋友|家人|聚会|约会|见面|friend|family|meet|친구|가족|모임|약속|만나|더치|정산", RegexOption.IGNORE_CASE) to setOf("friend", "family", "meet", "contacts_search", "map_places", "show_places"),
        Regex("ブリーフィング|朝の予定|早安簡報|予定|行事曆|日程|日历|行程|闹钟|计时|提醒|每天|每周|每月|待办|目标|习惯|简报|生日|农历|schedule|calendar|alarm|remind|todo|goal|habit|briefing|birthday|일정|캘린더|스케줄|알람|타이머|알림|알려 ?줘|리마인|매일|매주|매달|아침마다|할 ?일|목표|습관|루틴|브리핑|기념일|생일|음력", RegexOption.IGNORE_CASE) to
            setOf("schedule_list", "schedule_cancel", "task_done", "task_list", "phone_alarm", "goal_add", "goal_list", "goal_note", "routine_save", "routine_list", "routine_run", "routine_delete", "daily_brief", "lunar_to_solar", "phone_more"),
        Regex("天气|下雨|雨伞|雾霾|微尘|空气|气温|weather|rain|umbrella|dust|날씨|비 ?와|우산|미세먼지|기온|더워|추워", RegexOption.IGNORE_CASE) to setOf("weather"),
        Regex("电影|电视剧|综艺|movie|drama|netflix|영화|드라마|넷플릭스|OTT|상영|개봉|볼 ?만|시리즈|예능", RegexOption.IGNORE_CASE) to setOf("movie_info", "movie_times", "movie_book", "ott_where", "movie_reco"),
        Regex("视频|频道|预告|預告|予告|youtube|video|trailer|teaser|\\bmv\\b|유튜브|영상|쇼츠|채널|예고편|티저|뮤비|뮤직\\s*비디오", RegexOption.IGNORE_CASE) to setOf("youtube_videos", "youtube_transcript", "video_download", "my_video_download", "show_videos", "video_edit", "video_highlight"),
        Regex("가수|아이돌|콘서트|컴백|앨범|음방|팬", RegexOption.IGNORE_CASE) to setOf("idol_info"),
        Regex("노래|음악|재생|멈춰|다음 ?곡", RegexOption.IGNORE_CASE) to setOf("phone_more"),
        Regex("쇼츠|shorts|短视频|短影音|ショート", RegexOption.IGNORE_CASE) to setOf("phone_more"),
        Regex("会议|开会|会议记录|录音|纪要|meeting|minutes|record(ing)?|회의|미팅|녹음|녹취|회의록|화자", RegexOption.IGNORE_CASE) to
            setOf("phone_more", "notion_read", "notion_append", "notion_tips", "browser_open", "show_draft", "report_get", "report_saved"),
        Regex("邮件|邮箱|email|mail|메일|이메일|받은 ?편지|광고 ?메일", RegexOption.IGNORE_CASE) to setOf("show_mails", "site_connect", "propose_action", "contacts_search"),
        Regex("写|博客|报告|总结|摘要|翻译|笔记|notion|write|report|summar|translat|블로그|글 ?써|글쓰기|포스팅|올려|게시|초안|대본|자소서|보고서|요약|정리|노션|번역", RegexOption.IGNORE_CASE) to
            setOf("show_draft", "content_read", "content_list", "editor_insert", "editor_fields", "attach_photos", "naver_editor_write", "make_report", "report_get", "report_saved", "notion_read", "notion_append", "notion_tips", "clipboard"),
        Regex("记账|收据|花了|开支|订阅|退订|账单|水电费|话费|礼金|spending|receipt|subscription|bill|가계부|영수증|지출|쓴 ?돈|카드로|많이 ?쓴|얼마 ?썼|얼마 ?냈|냈지|소비|결혼식|장례|돌잔치|조의금|나가는 ?돈|원 ?나가|결제 ?문자|결제 ?내역|고정비|자동이체|정기 ?결제|구독|해지|고지서|요금|경조사|축의금|부의금|청첩장|부고", RegexOption.IGNORE_CASE) to setOf("spending", "event_ledger", "bills_subs", "receipt_list", "photo_record", "photo_look"),
        Regex("gov24|住民登[錄録]|證明|謄本|税|退税|补贴|福利|租房|房租|押金|全税|月租|房子|公寓|居民|证明|垃圾|分类|学校|tax|subsidy|rent|deposit|lease|housing|garbage|recycling|school|세금|소득세|부가세|종소세|세무|신고 ?기한|연말정산|홈택스|주민등록|초본|증명서|전입|환급|지원금|보조금|혜택|청약|부동산|전세|월세|실거래|아파트|민원|정부|등본|여권|쓰레기|분리수거|폐기물|급식|학교|학원|시간표", RegexOption.IGNORE_CASE) to
            setOf("hometax", "gov24", "real_estate", "trash_day", "school_info", "foreign_life"),
        Regex("药|症状|疼|生病|看病|急诊|健康|medicine|sick|symptom|emergency|약|증상|아파|병원|진료|응급|건강", RegexOption.IGNORE_CASE) to setOf("medical_find", "map_places", "show_places"),
        Regex("照片|截图|图片|画|相机|拍|文件|下载|手电筒|电池|设置|打开应用|复制|礼品券|photo|screenshot|image|camera|file|사진|캡처|스크린샷|이미지|그려|그림|카메라|찍어|편집|파일|첨부|다운|손전등|플래시|배터리|저장 ?공간|설정|앱 ?열|클립보드|복사|기프티콘|쿠폰함", RegexOption.IGNORE_CASE) to
            setOf("photo_look", "photo_edit", "file_pick", "files_list", "file_open", "camera_take", "image_generate", "video_edit", "flashlight", "phone_status", "settings_open", "app_open", "clipboard", "gifticon", "photo_record"),
        Regex("체류|비자|외국인 ?등록|출입국|하이코리아|1345|다문화|簽證|入管|在留|出入国|签证|居留|外国人登录|外国人登记|登录证|出入境|移民局|延期|滞留|大使馆|领事馆|visa|residence|ARC|immigration|embassy|hikorea", RegexOption.IGNORE_CASE) to
            setOf("foreign_life", "map_places", "show_places", "phone_more"),
        Regex("스킬|마켓|방금 한|이대로|다음에도|미니\\s*앱|앱.{0,6}만들|만들어.{0,8}앱|트래커|대시보드|체크리스트 ?앱|mini.?app|make.{0,12}app|小程序|迷你应用|迷你應用|ミニアプリ", RegexOption.IGNORE_CASE) to setOf("skill"),
        // [VVF 포크] 창고 WMS: 재고·로케이션·입고·피킹·출고·처리량
        Regex("재고|로케이션|선반|입고|출고|피킹|패킹|포장|송장|창고|\\bSKU\\b|\\bASN\\b|로트|유통기한|처리량|작업 ?지시|inventory|stock|warehouse|receiv|pick|ship", RegexOption.IGNORE_CASE) to
            setOf("wms_lookup"),
        Regex("ログイン|パスワード|登入|登录|password|log ?in|연결|로그인|계정|탈퇴|비밀번호", RegexOption.IGNORE_CASE) to setOf("site_connect"),
        Regex("기억|내 ?취향|좋아하|싫어하|알레르기", RegexOption.IGNORE_CASE) to setOf("taste_note"),
    )

    /** 부탁 글(최근 사용자 말 두세 개)과 스킬 절차 글로 도구를 고른다. 절차 글에 이름이 적힌 도구는 전부 넣는다 */
    fun pick(text: String, playbook: String, all: Collection<String>): Set<String> {
        val out = LinkedHashSet(CORE)
        for ((re, names) in GROUPS) if (re.containsMatchIn(text)) out.addAll(names)
        // "아이유 요즘 뭐 해?"처럼 가수라는 낱말 없이 이름만 말해도 가수 도구를 넣는다
        if (com.kekestudio.kimchi.tools.idol.IdolNames.mentioned(text).isNotEmpty()) out.add("idol_info")
        if (playbook.isNotBlank()) all.forEach { n -> if (Regex("(?<![a-z_])" + Regex.escape(n) + "(?![a-z_])").containsMatchIn(playbook)) out.add(n) }
        return out.filter { it in all }.toSet()
    }

    /** 고른 것에 없는 도구가 필요할 때 AI 가 부르는 문. 부르면 다음 호출부터 도구를 전부 연다 */
    const val MORE = "more_tools"
    fun moreSchema(): org.json.JSONObject = ToolKit.fn(MORE,
        "지금 목록에 필요한 도구가 없을 때 부른다(전화·문자·일정·쇼핑·지도·영화·사진·가계부·세금·유튜브·글쓰기 등 100개 넘는 도구가 더 있다). 부르면 다음부터 전체 도구가 열린다. 목록에 있는 도구로 할 수 있으면 부르지 않는다.",
        org.json.JSONObject().put("need", ToolKit.s("무엇을 하려는지 한 줄")), emptyList())
}
