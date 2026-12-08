// 김치닷 PC 화면: 이 브라우저를 폰 김치닷의 "내 PC"로 짝지어, 부탁을 보내고 답·카드·진행을 받는다.
// 통로는 친구 중계(relay.gimchi.app) 그대로: 열쇠는 이 브라우저 안에서 만들고(꺼낼 수 없게 보관), 내용은 폰과 이 브라우저만 푼다.
(() => {
'use strict';
const RELAY = 'http://192.168.219.100:8799'; // [로컬시험] 원래 'https://relay.gimchi.app'
const enc = new TextEncoder(), dec = new TextDecoder();
const $ = (id) => document.getElementById(id);

// ---------- 글(5개 언어) ----------
const T = {
  ko: { title: '김치닷 PC', brand: '김치닷', safety: '확인 숫자', sideHint: '일은 폰의 김치닷이 해요. 결제는 폰에서 확인해요. 문자·전화는 폰에서 이 PC를 허용하면 여기서 바로 보낼 수 있어요.', clear: '대화 지우기', unlink: '연결 끊기',
    pairTitle: '폰의 김치닷과 연결', step1: '폰에서 김치닷을 열어요.', step2: '설정 → PC에서 쓰기 → QR 찍기를 눌러요.', step3: '이 화면의 QR을 찍고 연결을 눌러요.',
    pairFine: '대화 내용은 이 PC와 폰에서만 풀려요. 서버는 암호화된 내용을 전해 주기만 하고 읽을 수 없어요.', newqr: 'QR 새로 만들기', emptyTitle: '무엇을 해 드릴까요?', placeholder: '폰의 김치닷에게 부탁하기', send: '보내기',
    mobTitle: '김치닷 앱에서 열어 주세요', mobText: '안전을 위해 이 주소로는 연결되지 않아요. 김치닷 앱에서 설정 → PC에서 쓰기 → QR 찍기를 눌러 PC 화면의 QR을 찍어 주세요.', mobOpen: '김치닷에서 열기', mobGet: '앱이 없으면 받기',
    stPair: '연결 전', stPairSub: 'QR을 폰으로 찍어 주세요', stOn: '폰과 연결됨', stWait: '폰을 기다리는 중', stWaitSub: '폰에서 김치닷을 열어 주세요', stOff: '서버와 끊김', stOffSub: '다시 연결하는 중…',
    making: 'QR 만드는 중…', qrFail: 'QR을 만들지 못했어요. 잠시 뒤 새로 만들기를 눌러 주세요.', sending: '폰으로 보내는 중', waitPhone: '폰에서 김치닷을 열면 시작해요', got: '폰이 받았어요', thinking: '생각하는 중',
    stop: '그만', stopped: '그만했어요.', onPhone: '폰에서 확인', lost: '폰에서 연결을 끊었어요. 다시 QR로 연결해 주세요.', sendFail: '보내지 못했어요. 연결을 확인해 주세요.', timeout: '폰에서 답이 없어요. 폰의 김치닷이 열려 있는지 봐 주세요.',
    unlinkAsk: '이 PC와 폰의 연결을 끊을까요? 이 PC에 남은 대화도 지워요.', clearAsk: '이 PC에 남은 대화를 지울까요? (폰의 대화는 그대로예요)', won: '원', chips: ['오늘 서울 날씨 알려줘', '근처 약국 찾아줘', '오늘 일정 알려줘', '무선 이어폰 최저가 찾아줘'] },
  en: { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: 'Check code', sideHint: 'Your phone\'s Kimchi Dot does the work. Payments are confirmed on the phone. Texts and calls can be sent from here once you allow this PC on the phone.', clear: 'Clear chat', unlink: 'Disconnect',
    pairTitle: 'Connect to Kimchi Dot on your phone', step1: 'Open Kimchi Dot on your phone.', step2: 'Go to Settings → Use on PC → Scan QR.', step3: 'Scan this QR and tap Connect.',
    pairFine: 'Messages are readable only on this PC and your phone. The server only passes them along encrypted and cannot read them.', newqr: 'New QR', emptyTitle: 'What can I do for you?', placeholder: 'Ask Kimchi Dot on your phone', send: 'Send',
    mobTitle: 'Open this in the Kimchi Dot app', mobText: 'For safety this link cannot connect. In the Kimchi Dot app go to Settings → Use on PC → Scan QR and scan the QR on your PC screen.', mobOpen: 'Open in Kimchi Dot', mobGet: 'Get the app',
    stPair: 'Not connected', stPairSub: 'Scan the QR with your phone', stOn: 'Connected to phone', stWait: 'Waiting for phone', stWaitSub: 'Open Kimchi Dot on your phone', stOff: 'Server disconnected', stOffSub: 'Reconnecting…',
    making: 'Making QR…', qrFail: 'Could not make a QR. Tap New QR in a moment.', sending: 'Sending to phone', waitPhone: 'Starts when you open Kimchi Dot on your phone', got: 'Phone received it', thinking: 'Thinking',
    stop: 'Stop', stopped: 'Stopped.', onPhone: 'Confirm on phone', lost: 'The phone disconnected this PC. Please connect again with a QR.', sendFail: 'Could not send. Check the connection.', timeout: 'No answer from the phone. Check that Kimchi Dot is open.',
    unlinkAsk: 'Disconnect this PC from your phone? The chat kept on this PC is erased too.', clearAsk: 'Erase the chat kept on this PC? (The chat on your phone stays.)', won: ' KRW', chips: ["What's the weather in Seoul today?", 'Find a pharmacy nearby', "What's on my schedule today?", 'Find the lowest price for wireless earbuds'] },
  ja: { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: '確認番号', sideHint: '作業はスマホの Kimchi Dot が行います。決済はスマホで確認します。メッセージと電話は、スマホでこの PC を許可するとここから送れます。', clear: '会話を消す', unlink: '接続を切る',
    pairTitle: 'スマホの Kimchi Dot と接続', step1: 'スマホで Kimchi Dot を開きます。', step2: '設定 → PCで使う → QRを読み取る を押します。', step3: 'この画面のQRを読み取り、接続を押します。',
    pairFine: '会話の内容はこのPCとスマホだけで読めます。サーバーは暗号化された内容を届けるだけで、読むことはできません。', newqr: 'QRを作り直す', emptyTitle: '何をしましょうか？', placeholder: 'スマホの Kimchi Dot に頼む', send: '送信',
    mobTitle: 'Kimchi Dot アプリで開いてください', mobText: '安全のため、このリンクでは接続できません。Kimchi Dot アプリの 設定 → PCで使う → QRを読み取る で PC 画面の QR を読み取ってください。', mobOpen: 'Kimchi Dot で開く', mobGet: 'アプリを入手',
    stPair: '未接続', stPairSub: 'スマホでQRを読み取ってください', stOn: 'スマホと接続中', stWait: 'スマホを待っています', stWaitSub: 'スマホで Kimchi Dot を開いてください', stOff: 'サーバーと切断', stOffSub: '再接続しています…',
    making: 'QRを作成中…', qrFail: 'QRを作れませんでした。少ししてから作り直してください。', sending: 'スマホに送信中', waitPhone: 'スマホで Kimchi Dot を開くと始まります', got: 'スマホが受け取りました', thinking: '考え中',
    stop: '止める', stopped: '止めました。', onPhone: 'スマホで確認', lost: 'スマホ側で接続が切られました。もう一度QRで接続してください。', sendFail: '送信できませんでした。接続を確認してください。', timeout: 'スマホから返事がありません。Kimchi Dot が開いているか確認してください。',
    unlinkAsk: 'このPCとスマホの接続を切りますか？このPCに残った会話も消します。', clearAsk: 'このPCに残った会話を消しますか？（スマホの会話はそのままです）', won: 'ウォン', chips: ['今日のソウルの天気を教えて', '近くの薬局を探して', '今日の予定を教えて', 'ワイヤレスイヤホンの最安値を探して'] },
  'zh-CN': { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: '确认数字', sideHint: '工作由手机上的 Kimchi Dot 完成。付款在手机上确认。在手机上允许这台电脑后，可从这里直接发短信和打电话。', clear: '清除对话', unlink: '断开连接',
    pairTitle: '连接手机上的 Kimchi Dot', step1: '在手机上打开 Kimchi Dot。', step2: '点 设置 → 在电脑上使用 → 扫描二维码。', step3: '扫描本页的二维码，然后点连接。',
    pairFine: '对话内容只能在这台电脑和手机上解开。服务器只负责传递加密后的内容，无法读取。', newqr: '重新生成二维码', emptyTitle: '需要我做什么？', placeholder: '向手机上的 Kimchi Dot 提出请求', send: '发送',
    mobTitle: '请在 Kimchi Dot 应用中打开', mobText: '为了安全，这个链接不能连接。请在 Kimchi Dot 应用中点 设置 → 在电脑上使用 → 扫描二维码，扫描电脑屏幕上的二维码。', mobOpen: '在 Kimchi Dot 中打开', mobGet: '获取应用',
    stPair: '未连接', stPairSub: '请用手机扫描二维码', stOn: '已连接手机', stWait: '正在等待手机', stWaitSub: '请在手机上打开 Kimchi Dot', stOff: '与服务器断开', stOffSub: '正在重新连接…',
    making: '正在生成二维码…', qrFail: '无法生成二维码。请稍后点重新生成。', sending: '正在发送到手机', waitPhone: '在手机上打开 Kimchi Dot 后开始', got: '手机已收到', thinking: '思考中',
    stop: '停止', stopped: '已停止。', onPhone: '在手机上确认', lost: '手机已断开这台电脑。请重新用二维码连接。', sendFail: '发送失败。请检查连接。', timeout: '手机没有回应。请确认 Kimchi Dot 已打开。',
    unlinkAsk: '要断开这台电脑与手机的连接吗？这台电脑上保留的对话也会删除。', clearAsk: '要删除这台电脑上保留的对话吗？（手机上的对话不变）', won: '韩元', chips: ['今天首尔天气怎么样', '找附近的药店', '告诉我今天的日程', '找无线耳机的最低价'] },
  'zh-TW': { title: 'Kimchi Dot PC', brand: 'Kimchi Dot', safety: '確認數字', sideHint: '工作由手機上的 Kimchi Dot 完成。付款在手機上確認。在手機上允許這台電腦後，可從這裡直接傳簡訊和打電話。', clear: '清除對話', unlink: '中斷連線',
    pairTitle: '連接手機上的 Kimchi Dot', step1: '在手機上開啟 Kimchi Dot。', step2: '點 設定 → 在電腦上使用 → 掃描 QR。', step3: '掃描本頁的 QR，然後點連線。',
    pairFine: '對話內容只能在這台電腦和手機上解開。伺服器只負責傳遞加密後的內容，無法讀取。', newqr: '重新產生 QR', emptyTitle: '需要我做什麼？', placeholder: '向手機上的 Kimchi Dot 提出請求', send: '傳送',
    mobTitle: '請在 Kimchi Dot 應用程式中開啟', mobText: '為了安全，這個連結無法連線。請在 Kimchi Dot 應用程式中點 設定 → 在電腦上使用 → 掃描 QR，掃描電腦螢幕上的 QR。', mobOpen: '在 Kimchi Dot 中開啟', mobGet: '取得應用程式',
    stPair: '未連線', stPairSub: '請用手機掃描 QR', stOn: '已連接手機', stWait: '正在等待手機', stWaitSub: '請在手機上開啟 Kimchi Dot', stOff: '與伺服器中斷', stOffSub: '正在重新連線…',
    making: '正在產生 QR…', qrFail: '無法產生 QR。請稍後點重新產生。', sending: '正在傳送到手機', waitPhone: '在手機上開啟 Kimchi Dot 後開始', got: '手機已收到', thinking: '思考中',
    stop: '停止', stopped: '已停止。', onPhone: '在手機上確認', lost: '手機已中斷這台電腦。請重新用 QR 連線。', sendFail: '傳送失敗。請檢查連線。', timeout: '手機沒有回應。請確認 Kimchi Dot 已開啟。',
    unlinkAsk: '要中斷這台電腦與手機的連線嗎？這台電腦上保留的對話也會刪除。', clearAsk: '要刪除這台電腦上保留的對話嗎？（手機上的對話不變）', won: '韓元', chips: ['今天首爾天氣如何', '找附近的藥局', '告訴我今天的行程', '找無線耳機的最低價'] },
};
Object.entries({
  ko: { noData: '폰에서 답이 없어요. 폰의 김치닷을 열고, 최신 버전으로 업데이트해 주세요.', tabChat: '대화', tabDo: '해줘', tabPlans: '예약', doTitle: '해줘', doSearch: '부탁 찾기', plansTitle: '예약', reload: '새로 고침', schTitle: '예약 작업', ledTitle: '예약 모드 장부',
    loading: '폰에서 불러오는 중…', needPhone: '폰의 김치닷이 열려 있어야 불러올 수 있어요.', noSch: '예약 작업이 없어요. 대화에서 "매일 아침 7시에 날씨 알려줘"처럼 부탁해 보세요.', noLed: '받은 예약이 없어요.', ledOff: '예약 모드가 꺼져 있어요. 폰의 예약 모드에서 켤 수 있어요.',
    runNow: '지금 실행', once: '한 번', hourly: '매시간', daily: '매일', weekly: '매주', people: '명', noDo: '찾는 부탁이 없어요.', attach: '사진·파일 붙이기', mic: '말로 하기', tooBig: '파일이 너무 커요(한 개 600KB까지). 사진은 자동으로 줄여서 보내요.', badType: '사진, PDF, 글 파일만 붙일 수 있어요.', maxFiles: '한 번에 3개까지 붙일 수 있어요.', fileFail: '파일을 폰에 보내지 못했어요', withFiles: '붙인 파일을 보고 알려줘', stConfirmed: '확정', stPending: '대기', stCancelled: '취소', listening: '듣는 중…' },
  en: { noData: 'No answer from your phone. Open Kimchi Dot on the phone and update it to the latest version.', tabChat: 'Chat', tabDo: 'Do it', tabPlans: 'Bookings', doTitle: 'Do it', doSearch: 'Find a request', plansTitle: 'Bookings', reload: 'Refresh', schTitle: 'Scheduled tasks', ledTitle: 'Booking ledger',
    loading: 'Loading from your phone…', needPhone: 'Kimchi Dot must be open on your phone to load this.', noSch: 'No scheduled tasks. Try asking "Tell me the weather every morning at 7".', noLed: 'No bookings yet.', ledOff: 'Booking mode is off. Turn it on in Booking mode on your phone.',
    runNow: 'Run now', once: 'Once', hourly: 'Hourly', daily: 'Daily', weekly: 'Weekly', people: ' guest(s)', noDo: 'No matching request.', attach: 'Attach photo or file', mic: 'Speak', tooBig: 'File is too large (600KB each). Photos are shrunk automatically.', badType: 'Only photos, PDF and text files can be attached.', maxFiles: 'Up to 3 files at a time.', fileFail: 'Could not send the file to your phone', withFiles: 'Look at the attached files and tell me', stConfirmed: 'Confirmed', stPending: 'Pending', stCancelled: 'Cancelled', listening: 'Listening…' },
  ja: { noData: 'スマホから返事がありません。スマホで Kimchi Dot を開き、最新バージョンに更新してください。', tabChat: '会話', tabDo: 'やって', tabPlans: '予約', doTitle: 'やって', doSearch: '頼みごとを探す', plansTitle: '予約', reload: '更新', schTitle: '予約タスク', ledTitle: '予約モードの台帳',
    loading: 'スマホから読み込み中…', needPhone: 'スマホで Kimchi Dot を開いていると読み込めます。', noSch: '予約タスクはありません。「毎朝7時に天気を教えて」のように頼んでみてください。', noLed: '受けた予約はありません。', ledOff: '予約モードはオフです。スマホの予約モードでオンにできます。',
    runNow: '今すぐ実行', once: '1回', hourly: '毎時', daily: '毎日', weekly: '毎週', people: '名', noDo: '該当する頼みごとがありません。', attach: '写真・ファイルを添付', mic: '話して入力', tooBig: 'ファイルが大きすぎます（1つ600KBまで）。写真は自動で縮小して送ります。', badType: '写真、PDF、テキストファイルのみ添付できます。', maxFiles: '一度に3つまで添付できます。', fileFail: 'ファイルをスマホに送れませんでした', withFiles: '添付したファイルを見て教えて', stConfirmed: '確定', stPending: '保留', stCancelled: 'キャンセル', listening: '聞いています…' },
  'zh-CN': { noData: '手机没有回应。请在手机上打开 Kimchi Dot 并更新到最新版本。', tabChat: '对话', tabDo: '帮我做', tabPlans: '预约', doTitle: '帮我做', doSearch: '查找请求', plansTitle: '预约', reload: '刷新', schTitle: '定时任务', ledTitle: '预约模式账本',
    loading: '正在从手机读取…', needPhone: '需要在手机上打开 Kimchi Dot 才能读取。', noSch: '没有定时任务。试试说“每天早上7点告诉我天气”。', noLed: '还没有收到预约。', ledOff: '预约模式已关闭。可以在手机的预约模式中打开。',
    runNow: '立即执行', once: '一次', hourly: '每小时', daily: '每天', weekly: '每周', people: '人', noDo: '没有匹配的请求。', attach: '添加照片或文件', mic: '语音输入', tooBig: '文件太大（每个最多 600KB）。照片会自动缩小后发送。', badType: '只能添加照片、PDF 和文本文件。', maxFiles: '一次最多添加 3 个。', fileFail: '无法把文件发送到手机', withFiles: '看看附上的文件并告诉我', stConfirmed: '已确认', stPending: '待定', stCancelled: '已取消', listening: '正在听…' },
  'zh-TW': { noData: '手機沒有回應。請在手機上開啟 Kimchi Dot 並更新到最新版本。', tabChat: '對話', tabDo: '幫我做', tabPlans: '預約', doTitle: '幫我做', doSearch: '尋找請求', plansTitle: '預約', reload: '重新整理', schTitle: '排程工作', ledTitle: '預約模式帳本',
    loading: '正在從手機讀取…', needPhone: '需要在手機上開啟 Kimchi Dot 才能讀取。', noSch: '沒有排程工作。試試說「每天早上7點告訴我天氣」。', noLed: '還沒有收到預約。', ledOff: '預約模式已關閉。可以在手機的預約模式中開啟。',
    runNow: '立即執行', once: '一次', hourly: '每小時', daily: '每天', weekly: '每週', people: '人', noDo: '沒有符合的請求。', attach: '加入照片或檔案', mic: '語音輸入', tooBig: '檔案太大（每個最多 600KB）。照片會自動縮小後傳送。', badType: '只能加入照片、PDF 和文字檔。', maxFiles: '一次最多加入 3 個。', fileFail: '無法把檔案傳到手機', withFiles: '看看附上的檔案並告訴我', stConfirmed: '已確認', stPending: '待定', stCancelled: '已取消', listening: '正在聽…' },
}).forEach(([k, v]) => Object.assign(T[k], v));
Object.entries({
  ko: { coReq: '폰에 허용 요청 보내기', coReqSent: '폰에 알림을 보냈어요. 폰에서 켜 주세요.', coCallNow: '전화 걸기', coConfirmDial: '{to} 에 지금 내 폰으로 전화를 걸까요?', coLog: '통화 기록', coUse: '이 번호', tabCo: '전화·문자', coOff: '폰에서 이 PC를 허용하면 여기서 문자를 읽고 바로 보내고, AI 전화를 걸 수 있어요.', coHow: '폰의 김치닷 → 설정 → PC에서 쓰기 → 이 PC의 「이 PC에서 전화·문자」를 켜 주세요.', coAsk: '허용 전에는 폰의 승인 카드로 보내요.', coTo: '받는 번호', coText: '보낼 내용', coSend: '보내기', coViaPhone: '폰에서 승인하고 보내기', coNew: '새 문자', coSms: '문자', coCall: '전화', coGoal: '용건 (예: 내일 3시 예약 되는지 물어봐 줘)', coAi: 'AI 전화 걸기', coDial: '폰에서 걸기', coNoAi: 'AI 전화는 폰에서 한국AI통신 070 번호를 연결해야 쓸 수 있어요.', coNoRead: '이 폰에서는 김치닷이 문자를 읽을 수 없어요(문자 권한 확인).', coNoThreads: '문자가 없어요.', coPick: '왼쪽에서 대화를 고르거나 새 문자를 보내세요.', coCalls: 'AI 전화 기록', coNoCalls: '아직 건 전화가 없어요.', coConfirmSms: '{to} 에게 이 문자를 지금 보낼까요?', coConfirmCall: '{to} 에게 AI가 지금 전화를 걸까요?', coSending: '보내는 중…', coAskSms: '{to} 에게 "{text}" 라고 문자 보내 줘', coAskCall: '{to} 에 전화해서 {text}', cmShop: '쇼핑실', cmGoals: '목표', cmPrice: '가격 알림', cmOrders: '주문 조회', cmReorder: '다시 주문', cmReceipts: '영수증', cmSpent: '이번 달 쓴 돈', cmMalls: '쇼핑몰 연결', cmLowest: '최저가 찾기', cmShopPh: '찾을 물건 이름', cmAskLowest: '{x} 여러 쇼핑몰에서 최저가 찾아 줘', cmAskPrice: '가격 알림 목록 보여 줘', cmAskOrders: '최근 주문 내역 보여 줘', cmAskReorder: '지난번에 산 것 다시 주문하고 싶어', cmAskReceipts: '영수증 목록 보여 줘', cmAskSpent: '이번 달에 얼마 썼는지 정리해 줘', cmAskGoals: '장기 목표 목록 보여 줘', tabCm: '김치총무', cmWorking: '일하는 중', cmIdle: '쉬는 중', cmCommand: '지휘실', cmPlan: '일정실', cmLink: '연결실', cmLounge: '라운지', cmArchive: '자료실', cmCheck: '점검실', cmAsk: '무엇을 맡길까요?', cmSend: '맡기기', cmStop: '그만', cmFocus: '집중 중', cmMeeting: '회의 중', cmMoving: '이동 중', cmRest: '쉬는 중', cmStatusPh: '내 상태 한 줄', cmSet: '적용', cmTasks: '할 일', cmSch: '예약·루틴', cmWatch: '알림·목표', cmBooking: '예약 모드', cmConn: '연결된 앱', cmAi: 'AI 연결', cmPcs: 'PC', cmFriends: '친구', cmMemo: '메모판', cmMemoPh: '메모 붙이기', cmAdd: '붙이기', cmToTask: '할 일로', cmDel: '지우기', cmDone: '끝냄', cmMem: '기억', cmMeet: '회의록', cmAtt: '첨부', cmOn: '켜짐', cmOff: '꺼짐', cmNeed: '연결 필요', cmNotif: '알림', cmOntime: '제때 실행', cmSms: '문자', cmListen: '알림 읽기', cmVer: '버전', cmFix: '꺼진 것은 폰의 김치총무 → 점검실에서 켤 수 있어요.', cmOpenPlans: '예약 탭에서 보기', cmNoTasks: '열린 할 일이 없어요.', cmNoMemo: '붙여 둔 메모가 없어요.' },
  en: { coReq: 'Send an allow request to the phone', coReqSent: 'Sent a notification to your phone. Turn it on there.', coCallNow: 'Call', coConfirmDial: 'Call {to} from your phone now?', coLog: 'Call history', coUse: 'Use number', tabCo: 'Calls & texts', coOff: 'Allow this PC on your phone to read texts, send them right away and place AI calls from here.', coHow: 'On the phone: Kimchi Dot → Settings → Use on PC → turn on “Calls & texts from this PC”.', coAsk: 'Until then, sending goes through the approval card on your phone.', coTo: 'Number', coText: 'Message', coSend: 'Send', coViaPhone: 'Approve on phone and send', coNew: 'New text', coSms: 'Texts', coCall: 'Calls', coGoal: 'Purpose (e.g. ask if 3 pm tomorrow is available)', coAi: 'Place AI call', coDial: 'Dial on phone', coNoAi: 'AI calls need a KoreaAITel 070 number connected on the phone.', coNoRead: 'Kimchi Dot cannot read texts on this phone (check the SMS permission).', coNoThreads: 'No texts.', coPick: 'Pick a conversation on the left or send a new text.', coCalls: 'AI call history', coNoCalls: 'No calls yet.', coConfirmSms: 'Send this text to {to} now?', coConfirmCall: 'Have the AI call {to} now?', coSending: 'Sending…', coAskSms: 'Text {to} saying "{text}"', coAskCall: 'Call {to} and {text}', cmShop: 'Shopping', cmGoals: 'Goals', cmPrice: 'Price alerts', cmOrders: 'Orders', cmReorder: 'Reorder', cmReceipts: 'Receipts', cmSpent: 'Spent this month', cmMalls: 'Linked malls', cmLowest: 'Find lowest price', cmShopPh: 'Product name', cmAskLowest: 'Find the lowest price for {x} across shopping malls', cmAskPrice: 'Show my price alerts', cmAskOrders: 'Show my recent orders', cmAskReorder: 'I want to reorder something I bought before', cmAskReceipts: 'Show my receipts', cmAskSpent: 'Summarize how much I spent this month', cmAskGoals: 'Show my long-term goals', tabCm: 'Manager', cmWorking: 'Working', cmIdle: 'Idle', cmCommand: 'Command', cmPlan: 'Planning', cmLink: 'Links', cmLounge: 'Lounge', cmArchive: 'Archive', cmCheck: 'Checks', cmAsk: 'What should I handle?', cmSend: 'Send', cmStop: 'Stop', cmFocus: 'Focusing', cmMeeting: 'In a meeting', cmMoving: 'On the move', cmRest: 'Resting', cmStatusPh: 'My status in one line', cmSet: 'Set', cmTasks: 'To-dos', cmSch: 'Scheduled', cmWatch: 'Alerts & goals', cmBooking: 'Booking mode', cmConn: 'Linked apps', cmAi: 'AI', cmPcs: 'PCs', cmFriends: 'Friends', cmMemo: 'Memo board', cmMemoPh: 'Add a memo', cmAdd: 'Add', cmToTask: 'To-do', cmDel: 'Delete', cmDone: 'Done', cmMem: 'Memory', cmMeet: 'Meeting notes', cmAtt: 'Attachments', cmOn: 'On', cmOff: 'Off', cmNeed: 'Needs setup', cmNotif: 'Notifications', cmOntime: 'On-time runs', cmSms: 'Texts', cmListen: 'Notification access', cmVer: 'Version', cmFix: 'Turn things on from Kimchi Manager → Checks on the phone.', cmOpenPlans: 'Open in Bookings', cmNoTasks: 'No open to-dos.', cmNoMemo: 'No memos yet.' },
  ja: { coReq: 'スマホに許可リクエストを送る', coReqSent: 'スマホに通知を送りました。スマホでオンにしてください。', coCallNow: '電話をかける', coConfirmDial: '{to} に今スマホから電話をかけますか？', coLog: '通話履歴', coUse: 'この番号', tabCo: '電話・メッセージ', coOff: 'スマホでこの PC を許可すると、ここでメッセージを読み、すぐ送信し、AI 電話をかけられます。', coHow: 'スマホの Kimchi Dot → 設定 → PC で使う → 「この PC から電話・メッセージ」をオンにしてください。', coAsk: '許可するまでは、スマホの承認カードで送ります。', coTo: '送り先の番号', coText: '送る内容', coSend: '送信', coViaPhone: 'スマホで承認して送る', coNew: '新しいメッセージ', coSms: 'メッセージ', coCall: '電話', coGoal: '用件（例: 明日3時に予約できるか聞いて）', coAi: 'AI 電話をかける', coDial: 'スマホでかける', coNoAi: 'AI 電話はスマホで KoreaAITel の 070 番号を連携すると使えます。', coNoRead: 'このスマホでは Kimchi Dot がメッセージを読めません（SMS 権限を確認）。', coNoThreads: 'メッセージがありません。', coPick: '左で会話を選ぶか、新しいメッセージを送ってください。', coCalls: 'AI 電話の履歴', coNoCalls: 'まだ電話をかけていません。', coConfirmSms: '{to} にこのメッセージを今送りますか？', coConfirmCall: '{to} に AI が今電話をかけますか？', coSending: '送信中…', coAskSms: '{to} に「{text}」とメッセージを送って', coAskCall: '{to} に電話して {text}', cmShop: 'ショッピング室', cmGoals: '目標', cmPrice: '価格通知', cmOrders: '注文の確認', cmReorder: '再注文', cmReceipts: 'レシート', cmSpent: '今月の支出', cmMalls: 'モール連携', cmLowest: '最安値を探す', cmShopPh: '探す商品の名前', cmAskLowest: '{x} の最安値を複数のモールで探して', cmAskPrice: '価格通知の一覧を見せて', cmAskOrders: '最近の注文履歴を見せて', cmAskReorder: '前に買ったものをもう一度注文したい', cmAskReceipts: 'レシートの一覧を見せて', cmAskSpent: '今月いくら使ったかまとめて', cmAskGoals: '長期目標の一覧を見せて', tabCm: 'キムチ総務', cmWorking: '作業中', cmIdle: '待機中', cmCommand: '指揮室', cmPlan: '予定室', cmLink: '連携室', cmLounge: 'ラウンジ', cmArchive: '資料室', cmCheck: '点検室', cmAsk: '何を任せますか？', cmSend: '任せる', cmStop: '止める', cmFocus: '集中中', cmMeeting: '会議中', cmMoving: '移動中', cmRest: '休憩中', cmStatusPh: '自分の状態をひとこと', cmSet: '適用', cmTasks: 'やること', cmSch: '予約・ルーティン', cmWatch: '通知・目標', cmBooking: '予約モード', cmConn: '連携アプリ', cmAi: 'AI 接続', cmPcs: 'PC', cmFriends: '友だち', cmMemo: 'メモボード', cmMemoPh: 'メモを貼る', cmAdd: '貼る', cmToTask: 'やることへ', cmDel: '消す', cmDone: '完了', cmMem: '記憶', cmMeet: '議事録', cmAtt: '添付', cmOn: 'オン', cmOff: 'オフ', cmNeed: '設定が必要', cmNotif: '通知', cmOntime: '時間どおり実行', cmSms: 'メッセージ', cmListen: '通知の読み取り', cmVer: 'バージョン', cmFix: 'オフの項目はスマホのキムチ総務 → 点検室でオンにできます。', cmOpenPlans: '予約タブで見る', cmNoTasks: '残っているやることはありません。', cmNoMemo: 'メモはまだありません。' },
  'zh-CN': { coReq: '向手机发送允许请求', coReqSent: '已向手机发送通知，请在手机上开启。', coCallNow: '拨打电话', coConfirmDial: '现在用手机给 {to} 打电话吗？', coLog: '通话记录', coUse: '用此号码', tabCo: '电话·短信', coOff: '在手机上允许这台电脑后，可在这里读取短信、直接发送并拨打 AI 电话。', coHow: '手机上的 Kimchi Dot → 设置 → 在电脑上使用 → 打开“从这台电脑打电话·发短信”。', coAsk: '允许之前，发送会经过手机上的批准卡片。', coTo: '对方号码', coText: '发送内容', coSend: '发送', coViaPhone: '在手机上批准后发送', coNew: '新短信', coSms: '短信', coCall: '电话', coGoal: '事由（例如：问问明天3点能否预约）', coAi: '拨打 AI 电话', coDial: '在手机上拨打', coNoAi: 'AI 电话需要在手机上连接 KoreaAITel 的 070 号码。', coNoRead: '这部手机上 Kimchi Dot 无法读取短信（请检查短信权限）。', coNoThreads: '没有短信。', coPick: '在左侧选择会话，或发送新短信。', coCalls: 'AI 电话记录', coNoCalls: '还没有拨打过电话。', coConfirmSms: '现在把这条短信发给 {to} 吗？', coConfirmCall: '现在让 AI 给 {to} 打电话吗？', coSending: '发送中…', coAskSms: '给 {to} 发短信说“{text}”', coAskCall: '给 {to} 打电话，{text}', cmShop: '购物室', cmGoals: '目标', cmPrice: '价格提醒', cmOrders: '订单查询', cmReorder: '再次购买', cmReceipts: '收据', cmSpent: '本月支出', cmMalls: '商城连接', cmLowest: '找最低价', cmShopPh: '要找的商品名称', cmAskLowest: '帮我在多个商城找 {x} 的最低价', cmAskPrice: '给我看价格提醒列表', cmAskOrders: '给我看最近的订单', cmAskReorder: '我想再买一次之前买过的东西', cmAskReceipts: '给我看收据列表', cmAskSpent: '帮我整理这个月花了多少钱', cmAskGoals: '给我看长期目标列表', tabCm: '总务', cmWorking: '工作中', cmIdle: '待命', cmCommand: '指挥室', cmPlan: '日程室', cmLink: '连接室', cmLounge: '休息室', cmArchive: '资料室', cmCheck: '检查室', cmAsk: '要交给我什么？', cmSend: '交给我', cmStop: '停止', cmFocus: '专注中', cmMeeting: '开会中', cmMoving: '外出中', cmRest: '休息中', cmStatusPh: '一句话写下我的状态', cmSet: '应用', cmTasks: '待办', cmSch: '预约·例行', cmWatch: '提醒·目标', cmBooking: '预约模式', cmConn: '已连接应用', cmAi: 'AI 连接', cmPcs: '电脑', cmFriends: '朋友', cmMemo: '便签板', cmMemoPh: '贴便签', cmAdd: '贴上', cmToTask: '转为待办', cmDel: '删除', cmDone: '完成', cmMem: '记忆', cmMeet: '会议记录', cmAtt: '附件', cmOn: '已开启', cmOff: '已关闭', cmNeed: '需要设置', cmNotif: '通知', cmOntime: '准时运行', cmSms: '短信', cmListen: '读取通知', cmVer: '版本', cmFix: '关闭的项目可在手机的总务 → 检查室中开启。', cmOpenPlans: '在预约标签中查看', cmNoTasks: '没有未完成的待办。', cmNoMemo: '还没有便签。' },
  'zh-TW': { coReq: '向手機傳送允許請求', coReqSent: '已向手機傳送通知，請在手機上開啟。', coCallNow: '撥打電話', coConfirmDial: '現在用手機打電話給 {to} 嗎？', coLog: '通話記錄', coUse: '用此號碼', tabCo: '電話·簡訊', coOff: '在手機上允許這台電腦後，可在這裡讀取簡訊、直接傳送並撥打 AI 電話。', coHow: '手機上的 Kimchi Dot → 設定 → 在電腦上使用 → 開啟「從這台電腦打電話·傳簡訊」。', coAsk: '允許之前，傳送會經過手機上的核准卡片。', coTo: '對方號碼', coText: '傳送內容', coSend: '傳送', coViaPhone: '在手機上核准後傳送', coNew: '新簡訊', coSms: '簡訊', coCall: '電話', coGoal: '事由（例如：問問明天3點能否預約）', coAi: '撥打 AI 電話', coDial: '在手機上撥打', coNoAi: 'AI 電話需要在手機上連結 KoreaAITel 的 070 號碼。', coNoRead: '這支手機上 Kimchi Dot 無法讀取簡訊（請檢查簡訊權限）。', coNoThreads: '沒有簡訊。', coPick: '在左側選擇對話，或傳送新簡訊。', coCalls: 'AI 電話記錄', coNoCalls: '還沒有撥打過電話。', coConfirmSms: '現在把這則簡訊傳給 {to} 嗎？', coConfirmCall: '現在讓 AI 打電話給 {to} 嗎？', coSending: '傳送中…', coAskSms: '傳簡訊給 {to} 說「{text}」', coAskCall: '打電話給 {to}，{text}', cmShop: '購物室', cmGoals: '目標', cmPrice: '價格提醒', cmOrders: '訂單查詢', cmReorder: '再次購買', cmReceipts: '收據', cmSpent: '本月支出', cmMalls: '商城連結', cmLowest: '找最低價', cmShopPh: '要找的商品名稱', cmAskLowest: '幫我在多個商城找 {x} 的最低價', cmAskPrice: '給我看價格提醒清單', cmAskOrders: '給我看最近的訂單', cmAskReorder: '我想再買一次之前買過的東西', cmAskReceipts: '給我看收據清單', cmAskSpent: '幫我整理這個月花了多少錢', cmAskGoals: '給我看長期目標清單', tabCm: '總務', cmWorking: '工作中', cmIdle: '待命', cmCommand: '指揮室', cmPlan: '行程室', cmLink: '連結室', cmLounge: '交誼廳', cmArchive: '資料室', cmCheck: '檢查室', cmAsk: '要交給我什麼？', cmSend: '交給我', cmStop: '停止', cmFocus: '專注中', cmMeeting: '開會中', cmMoving: '外出中', cmRest: '休息中', cmStatusPh: '一句話寫下我的狀態', cmSet: '套用', cmTasks: '待辦', cmSch: '預約·例行', cmWatch: '提醒·目標', cmBooking: '預約模式', cmConn: '已連結應用程式', cmAi: 'AI 連接', cmPcs: '電腦', cmFriends: '朋友', cmMemo: '便利貼板', cmMemoPh: '貼便利貼', cmAdd: '貼上', cmToTask: '轉為待辦', cmDel: '刪除', cmDone: '完成', cmMem: '記憶', cmMeet: '會議記錄', cmAtt: '附件', cmOn: '已開啟', cmOff: '已關閉', cmNeed: '需要設定', cmNotif: '通知', cmOntime: '準時執行', cmSms: '簡訊', cmListen: '讀取通知', cmVer: '版本', cmFix: '關閉的項目可在手機的總務 → 檢查室中開啟。', cmOpenPlans: '在預約分頁中查看', cmNoTasks: '沒有未完成的待辦。', cmNoMemo: '還沒有便利貼。' },
}).forEach(([k, v]) => Object.assign(T[k], v));
let lang = 'ko';
const t = (k) => (T[lang] && T[lang][k]) || T.ko[k] || k;
function pickLang() {
  let saved = null; try { saved = localStorage.getItem('lang'); } catch {}
  const l = new URLSearchParams(location.search).get('lang') || saved || navigator.language || 'ko';
  return /^zh/i.test(l) ? (/TW|HK|Hant/i.test(l) ? 'zh-TW' : 'zh-CN') : /^ko/i.test(l) ? 'ko' : /^ja/i.test(l) ? 'ja' : 'en';
}
function applyLang() {
  document.documentElement.lang = lang; document.title = t('title'); $('lang').value = lang;
  document.querySelectorAll('[data-t]').forEach((n) => { n.textContent = t(n.dataset.t); });
  document.querySelectorAll('[data-ph]').forEach((n) => { n.placeholder = t(n.dataset.ph); });
  document.querySelectorAll('[data-title]').forEach((n) => { n.title = t(n.dataset.title); n.setAttribute('aria-label', t(n.dataset.title)); });
  const chips = $('chips'); chips.textContent = '';
  t('chips').forEach((c) => { const b = document.createElement('button'); b.type = 'button'; b.className = 'chip'; b.textContent = c; b.onclick = () => ask(c); chips.appendChild(b); });
  paintState(); render(); renderDo(); renderPlans(); renderCm(); renderCo();
  if (doLang && doLang !== lang) { doData = null; if (tab === 'dolist') loadDo(); }
}

// ---------- 작은 도구 ----------
const b64 = (u8) => { let s = ''; const a = new Uint8Array(u8); for (let i = 0; i < a.length; i += 0x8000) s += String.fromCharCode.apply(null, a.subarray(i, i + 0x8000)); return btoa(s); };
const unb64 = (s) => Uint8Array.from(atob(String(s).replace(/-/g, '+').replace(/_/g, '/').replace(/\s/g, '')), (c) => c.charCodeAt(0));
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
const sha256 = (d) => crypto.subtle.digest('SHA-256', typeof d === 'string' ? enc.encode(d) : d);
/** 안드로이드는 서명을 DER 로, 브라우저는 r|s 64바이트로 쓴다 → 서로 바꿔 준다 */
function derToRaw(der) {
  let i = 2; if (der[1] & 0x80) i += der[1] & 0x7f;
  const rl = der[i + 1]; const r = der.slice(i + 2, i + 2 + rl); i = i + 2 + rl;
  const sl = der[i + 1]; const s = der.slice(i + 2, i + 2 + sl);
  const fix = (x) => { while (x.length > 32 && x[0] === 0) x = x.slice(1); const o = new Uint8Array(32); o.set(x, 32 - x.length); return o; };
  const out = new Uint8Array(64); out.set(fix(r), 0); out.set(fix(s), 32); return out;
}
function rawToDer(raw) {
  const part = (x) => { let i = 0; while (i < x.length - 1 && x[i] === 0) i++; x = x.slice(i); if (x[0] & 0x80) { const y = new Uint8Array(x.length + 1); y.set(x, 1); x = y; } return x; };
  const r = part(raw.slice(0, 32)), s = part(raw.slice(32));
  const out = new Uint8Array(6 + r.length + s.length);
  out[0] = 0x30; out[1] = 4 + r.length + s.length; out[2] = 2; out[3] = r.length; out.set(r, 4); out[4 + r.length] = 2; out[5 + r.length] = s.length; out.set(s, 6 + r.length);
  return out;
}
async function idOf(signPubB64) {
  const h = new Uint8Array(await sha256(unb64(signPubB64))).slice(0, 10);
  const A = 'abcdefghijklmnopqrstuvwxyz234567'; let bits = 0, val = 0, out = '';
  for (const b of h) { val = ((val << 8) | b) & 0xffff; bits += 8; while (bits >= 5) { out += A[(val >>> (bits - 5)) & 31]; bits -= 5; } }
  return out;
}

// ---------- 이 브라우저 보관함(IndexedDB): 열쇠는 꺼낼 수 없는 형태로 ----------
const db = new Promise((res, rej) => { const r = indexedDB.open('kimchidot-pc', 1); r.onupgradeneeded = () => r.result.createObjectStore('kv'); r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); });
const idb = async (mode, fn) => { const d = await db; return new Promise((res, rej) => { const tx = d.transaction('kv', mode); const q = fn(tx.objectStore('kv')); tx.oncomplete = () => res(q && q.result); tx.onerror = () => rej(tx.error); }); };
const kvGet = (k) => idb('readonly', (s) => s.get(k));
const kvSet = (k, v) => idb('readwrite', (s) => s.put(v, k));
const kvClear = () => idb('readwrite', (s) => s.clear());

// ---------- 상태 ----------
let me = null;        // { id, sign, dh, signPub, dhPub }
let phone = null;     // { id, name, dh_pub, sign_pub, dh_sig }
let msgs = [];        // 이 PC 에 남기는 대화
let ws = null, wsUp = false, phoneLive = null, backoff = 1500, lastPong = 0;
let seen = new Set();
const pending = new Map();   // rid → 타이머

// ---------- 서명·암호 ----------
async function signRaw(text) { return new Uint8Array(await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, me.sign.privateKey, enc.encode(text))); }
async function verifyText(signPubB64, text, sigB64) {
  try {
    const key = await crypto.subtle.importKey('spki', unb64(signPubB64), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
    let sig = unb64(sigB64); if (sig.length !== 64) sig = derToRaw(sig);
    return await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, key, sig, enc.encode(text));
  } catch { return false; }
}
const kid = async (pubB64) => hex(await sha256(unb64(pubB64))).slice(0, 8);
async function aesKey(shared, salt, usage) {
  const ikm = await crypto.subtle.importKey('raw', shared, 'HKDF', false, ['deriveBits']);
  const okm = await crypto.subtle.deriveBits({ name: 'HKDF', hash: 'SHA-256', salt, info: enc.encode('kimchi-v2') }, ikm, 256);
  return crypto.subtle.importKey('raw', okm, 'AES-GCM', false, [usage]);
}
/** 폰 앱(Friends.seal)과 같은 v2 봉인 */
async function seal(plain) {
  const eph = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const ephSpki = new Uint8Array(await crypto.subtle.exportKey('spki', eph.publicKey));
  const peer = await crypto.subtle.importKey('spki', unb64(phone.dh_pub), { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const shared = await crypto.subtle.deriveBits({ name: 'ECDH', public: peer }, eph.privateKey, 256);
  const head = `v2.${b64(ephSpki)}.${await kid(phone.dh_pub)}`;
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv, additionalData: enc.encode(head), tagLength: 128 }, await aesKey(shared, ephSpki, 'encrypt'), enc.encode(plain));
  const body = `${head}.${b64(iv)}.${b64(ct)}`;
  return `${body}.${b64(rawToDer(await signRaw(body)))}`;
}
async function open(box) {
  try {
    const p = box.split('.'); if (p.length !== 6 || p[0] !== 'v2') return null;
    const body = box.slice(0, box.lastIndexOf('.'));
    if (!(await verifyText(phone.sign_pub, body, p[5]))) return null;   // 내 폰이 서명한 게 아니면 버린다
    if (p[2] !== await kid(me.dhPub)) return null;
    const ephPub = await crypto.subtle.importKey('spki', unb64(p[1]), { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    const shared = await crypto.subtle.deriveBits({ name: 'ECDH', public: ephPub }, me.dh.privateKey, 256);
    const pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: unb64(p[3]), additionalData: enc.encode(`v2.${p[1]}.${p[2]}`), tagLength: 128 }, await aesKey(shared, unb64(p[1]), 'decrypt'), unb64(p[4]));
    return dec.decode(pt);
  } catch { return null; }
}

// ---------- 중계 서버 ----------
async function sigFor(method, path, ts, body) { return b64(await signRaw(`${method}\n${path}\n${ts}\n${hex(await sha256(body))}`)); }
async function call(method, path, obj) {
  const body = obj ? JSON.stringify(obj) : '';
  const ts = String(Date.now());
  const h = { 'x-kimchi-ts': ts, 'x-kimchi-sig': await sigFor(method, path, ts, body) };
  if (method !== 'GET') h['content-type'] = 'application/json';
  if (me.id) h['x-kimchi-id'] = me.id;
  const r = await fetch(RELAY + path, { method, headers: h, body: method === 'GET' ? undefined : body });
  let j = {}; try { j = await r.json(); } catch {}
  if (!r.ok) { const e = new Error(j.error || String(r.status)); e.status = r.status; throw e; }
  return j;
}
function pcName() {
  const ua = navigator.userAgent;
  const os = /Windows/.test(ua) ? 'Windows' : /Mac OS X/.test(ua) ? 'Mac' : /CrOS/.test(ua) ? 'ChromeOS' : /Linux/.test(ua) ? 'Linux' : 'PC';
  const br = /Edg\//.test(ua) ? 'Edge' : /Whale/.test(ua) ? 'Whale' : /Firefox/.test(ua) ? 'Firefox' : /Chrome/.test(ua) ? 'Chrome' : /Safari/.test(ua) ? 'Safari' : 'Browser';
  return `PC · ${br} · ${os}`;
}
async function ensureMe() {
  const saved = await kvGet('me');
  if (saved && saved.id) { me = saved; return; }
  const sign = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign', 'verify']);
  const dh = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, false, ['deriveBits']);
  me = { id: '', sign, dh, signPub: b64(await crypto.subtle.exportKey('spki', sign.publicKey)), dhPub: b64(await crypto.subtle.exportKey('spki', dh.publicKey)) };
  const r = await call('POST', '/v1/register', { sign_pub: me.signPub, dh_pub: me.dhPub, name: pcName() });
  // 서버가 준 아이디를 그대로 믿지 않는다: 아이디는 내 서명 열쇠에서 나온 값이어야 한다. 다르면 QR 에 남의 PC 가 들어갈 수 있다(2026-11-27 보안 점검 D1)
  if (r.id !== await idOf(me.signPub)) throw new Error('id mismatch');
  me.id = r.id;
  // 받는 열쇠에 내 서명을 붙여 둔다(폰이 열쇠가 바뀌지 않았는지 확인)
  await call('POST', '/v1/prekey', { dh_pub: me.dhPub, dh_sig: b64(rawToDer(await signRaw('kimchi-dh\n' + me.dhPub))) });
  await kvSet('me', me);
}

// ---------- 짝 맺기 ----------
async function safetyCode() { const h = new Uint8Array(await sha256(me.id + '\n' + phone.id)); return String(((h[0] << 16) | (h[1] << 8) | h[2]) % 10000).padStart(4, '0'); }
async function newInvite() {
  $('qr').textContent = ''; $('qrmsg').textContent = t('making');
  try {
    const r = await call('POST', '/v1/invite', {});
    const url = `kimchidot://pc?c=${r.code}&p=${me.id}`; // [로컬시험] 원래는 `${location.origin}/pc/?c=..&p=..` — 앱 PcLink.parse 는 https://gimchi.app/pc 또는 kimchidot://pc 만 받는다
    const q = qrcode(0, 'M'); q.addData(url); q.make();
    $('qr').innerHTML = q.createSvgTag({ cellSize: 4, margin: 0, scalable: true });
    $('qr').dataset.url = url; $('qrmsg').textContent = '';
  } catch (e) { $('qrmsg').textContent = t('qrFail'); }
}
async function adoptPhone(fromId) {
  const fr = (await call('GET', '/v1/friends')).friends || [];
  const f = fr.find((x) => x.id === fromId) || (!fromId && fr.length === 1 ? fr[0] : null);
  if (!f) return false;
  // 중계 서버가 열쇠를 바꿔치지 못하게: 아이디가 서명 키에서 나온 것인지, 받는 열쇠에 그 서명이 붙었는지 확인
  if ((await idOf(f.sign_pub)) !== f.id) return false;
  // 받는 열쇠에는 반드시 폰의 서명이 붙어 있어야 한다(비어 있으면 서버가 열쇠를 바꿔 끼울 수 있다, D2)
  if (!f.dh_sig || !(await verifyText(f.sign_pub, 'kimchi-dh\n' + f.dh_pub, f.dh_sig))) return false;
  if (phone && phone.id !== f.id) return false;
  phone = { id: f.id, name: f.name || '', dh_pub: f.dh_pub, sign_pub: f.sign_pub, dh_sig: f.dh_sig || '' };
  await kvSet('phone', phone);
  return true;
}
async function unlink(silent) {
  if (!silent && !confirm(t('unlinkAsk'))) return;
  try { if (phone) { await sendPhone({ t: 'bye' }).catch(() => {}); await call('POST', '/v1/friend/remove', { id: phone.id }).catch(() => {}); } } catch {}
  phone = null; msgs = []; phoneLive = null; pending.forEach(clearTimeout); pending.clear();
  doData = null; sch = null; led = null; atts = []; tab = 'chat'; lastSync = 0;
  await idb('readwrite', (s) => { s.delete('phone'); s.delete('msgs'); s.delete('dolist'); });
  show(); newInvite();
}

// ---------- 폰과 주고받기 ----------
async function sendPhone(obj) {
  const r = await call('POST', '/v1/send', { to: phone.id, kind: 'pc_msg', box: await seal(JSON.stringify({ ...obj, at: Date.now() })) });
  phoneLive = !!r.live; paintState(); return r;
}
async function onRelay(m) {
  if (m.n) { if (seen.has(m.n)) return; seen.add(m.n); }
  if (m.kind === 'friend_added' && !phone) { if (await adoptPhone(m.from)) { show(); hello(); } }
  else if (m.kind === 'key' && phone && m.from === phone.id) { const keep = phone; phone = null; if (!(await adoptPhone(keep.id).catch(() => false))) phone = keep; }
  else if (m.kind === 'pc_msg' && phone && m.from === phone.id) {
    const plain = await open(m.box);
    if (plain) { phoneLive = true; try { onPhone(JSON.parse(plain)); } catch {} paintState(); }
  }
}
function find(rid) { return msgs.find((x) => x.role === 'bot' && x.rid === rid); }
function onPhone(p) {
  if (p.t === 'bye') { unlink(true).then(() => alert(t('lost'))); return; }
  if (p.t === 'state') { if (p.name && phone.name !== p.name) { phone.name = p.name; kvSet('phone', phone); } syncHistory(); return; }
  if (p.t === 'data') { onData(p); return; }
  if (p.t === 'fileerr') { const b0 = find(p.rid); if (b0 && b0.status === 'run') { b0.warn = `${t('fileFail')}: ${String(p.name || '').slice(0, 60)}`; render(); } return; }
  const b = find(p.rid); if (!b) return;
  if (b.status === 'done' || b.status === 'err') return;
  clearTimeout(pending.get(p.rid));
  if (p.t === 'ack') { b.status = 'run'; b.note = t('got'); arm(p.rid, 300000); }
  else if (p.t === 'step') { b.status = 'run'; b.note = String(p.text || '').slice(0, 200); if (b.note && b.steps[b.steps.length - 1] !== b.note) b.steps.push(b.note); if (b.steps.length > 30) b.steps.shift(); arm(p.rid, 300000); }
  else if (p.t === 'cards') { b.status = 'run'; if (Array.isArray(p.cards)) b.cards = p.cards; arm(p.rid, 300000); }
  else if (p.t === 'done') { b.status = 'done'; b.say = String(p.say || ''); if (Array.isArray(p.cards)) b.cards = p.cards; b.note = ''; pending.delete(p.rid); setTimeout(() => syncHistory(true), 2500); }
  else if (p.t === 'err') { b.status = 'err'; b.note = String(p.text || t('sendFail')); pending.delete(p.rid); }
  save(); render();
}
function arm(rid, ms) { pending.set(rid, setTimeout(() => { const b = find(rid); if (b && b.status !== 'done') { b.status = 'err'; b.note = t('timeout'); save(); render(); } }, ms)); }
function hello() { if (phone) sendPhone({ t: 'hello' }).catch(onSendError); }
function onSendError(e) { if (e && e.status === 403) unlink(true).then(() => alert(t('lost'))); }

async function ask(text) {
  text = String(text || '').trim();
  const files = atts.splice(0); paintAtts();
  if (!text && files.length) text = t('withFiles');
  if (!text || !phone) return;
  if (tab !== 'chat') setTab('chat');
  const rid = hex(crypto.getRandomValues(new Uint8Array(8)));
  msgs.push({ role: 'me', text, rid, files: files.map((f) => f.name) }, { role: 'bot', rid, say: '', cards: [], steps: [], status: 'run', note: t('sending') });
  save(); render(true);
  const b = find(rid);
  try {
    // 붙인 사진·파일은 부탁보다 먼저 보낸다(폰이 받아 두었다가 이 부탁의 첨부로 쓴다)
    for (const f of files) await sendPhone({ t: 'file', rid, name: f.name, mime: f.mime, b64: f.b64 });
    const r = await sendPhone({ t: 'ask', rid, text });
    if (b.status === 'run' && b.note === t('sending')) b.note = r.live ? t('thinking') : t('waitPhone');
    arm(rid, r.live ? 60000 : 600000);
  } catch (e) { b.status = 'err'; b.note = t('sendFail'); onSendError(e); }
  save(); render();
}
function stop(rid) { const b = find(rid); if (!b || b.status !== 'run') return; sendPhone({ t: 'stop', rid }).catch(() => {}); }

// ---------- 실시간 연결 ----------
async function connect() {
  if (ws || !me) return;
  try {
    const ts = String(Date.now());
    const u = `${RELAY.replace('https://', 'wss://').replace('http://', 'ws://')}/v1/ws?id=${me.id}&ts=${ts}&sig=${encodeURIComponent(await sigFor('GET', '/v1/ws', ts, ''))}`;
    const s = new WebSocket(u); ws = s;
    s.onopen = async () => { wsUp = true; backoff = 1500; lastPong = Date.now(); paintState(); await drain(); hello(); };
    s.onmessage = async (ev) => { let m; try { m = JSON.parse(ev.data); } catch { return; } if (m.type === 'pong') { lastPong = Date.now(); return; } if (m.type) return; await onRelay(m); if (m.n) call('POST', '/v1/ack', { upto: m.n }).catch(() => {}); };
    s.onclose = s.onerror = () => { if (ws !== s) return; ws = null; wsUp = false; paintState(); setTimeout(connect, backoff); backoff = Math.min(backoff * 2, 30000); };
  } catch { ws = null; setTimeout(connect, backoff); }
}
async function drain() {
  try {
    const a = (await call('GET', '/v1/inbox')).messages || []; let max = 0;
    for (const m of a) { max = Math.max(max, m.n || 0); await onRelay(m); }
    if (max) await call('POST', '/v1/ack', { upto: max });
  } catch {}
}
setInterval(() => {
  if (ws && ws.readyState === 1) { try { ws.send('{"type":"ping"}'); } catch {} if (Date.now() - lastPong > 70000) { try { ws.close(); } catch {} } }
}, 25000);
setInterval(() => { if (phone && wsUp && !document.hidden) hello(); }, 45000);
document.addEventListener('visibilitychange', () => { if (!document.hidden) { if (!ws) connect(); else hello(); } });

// ---------- 화면 ----------
function paintState() {
  const led = $('led'); led.className = 'led';
  let title, sub;
  if (!phone) { title = t('stPair'); sub = t('stPairSub'); }
  else if (!wsUp) { led.classList.add('off'); title = t('stOff'); sub = t('stOffSub'); }
  else if (phoneLive === false) { led.classList.add('wait'); title = t('stWait'); sub = t('stWaitSub'); }
  else { led.classList.add('on'); title = t('stOn'); sub = phone.name || ''; }
  $('stateTitle').textContent = title; $('stateSub').textContent = sub;
}
function show() {
  const mobile = /Android|iPhone|iPad/i.test(navigator.userAgent) && new URLSearchParams(location.search).get('c');
  const on = !!phone && !mobile;
  $('pair').hidden = !!phone || !!mobile; $('mobile').hidden = !mobile; $('tabs').hidden = !on;
  $('chat').hidden = !on || tab !== 'chat'; $('dolist').hidden = !on || tab !== 'dolist'; $('plans').hidden = !on || tab !== 'plans'; $('chongmu').hidden = !on || tab !== 'chongmu'; $('comms').hidden = !on || tab !== 'comms';
  $('unlink').hidden = !phone; $('clear').hidden = true;   // 대화는 폰의 기록을 그대로 보여 주므로 PC 에서만 지우는 단추는 숨긴다
  $('codeBox').hidden = !phone;
  if (phone) safetyCode().then((c) => { $('safeCode').textContent = c; });
  paintState(); render(true);
  if (phone && tab === 'chat') $('input').focus();
}
function save() { kvSet('msgs', msgs.slice(-80)).catch(() => {}); }
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const safeUrl = (u) => (/^https?:\/\//i.test(String(u || '')) ? String(u) : '');
function rich(s) {
  return esc(s).replace(/\*\*([^*\n]+)\*\*/g, '<b>$1</b>').replace(/(https?:\/\/[^\s<]+[^\s<.,)\]])/g, (u) => `<a href="${u}" target="_blank" rel="noopener noreferrer">${u}</a>`);
}
function el(tag, cls, text) { const n = document.createElement(tag); if (cls) n.className = cls; if (text != null) n.textContent = text; return n; }
function money(n) { return Number(n).toLocaleString('ko-KR') + t('won'); }
const LIST = new Set(['products', 'places', 'links', 'mails', 'videos', 'movies', 'reviews', 'deliveries', 'files']);
function itemNode(it, type) {
  // 주소 없는 장소는 지도 검색으로 연다
  const url = safeUrl(it.url || it.link) || (type === 'places' && (it.title || it.name) ? 'https://map.naver.com/p/search/' + encodeURIComponent(((it.title || it.name) + ' ' + (it.address || '')).trim()) : '');
  const n = el(url ? 'a' : 'div', 'item'); if (url) { n.href = url; n.target = '_blank'; n.rel = 'noopener noreferrer'; }
  const img = safeUrl(it.image || it.thumbnail || it.img);
  if (img) { const i = el('img'); i.loading = 'lazy'; i.referrerPolicy = 'no-referrer'; i.alt = ''; i.src = img; i.onerror = () => i.remove(); n.appendChild(i); }
  const box = el('div'); n.appendChild(box);
  box.appendChild(el('div', 't', it.title || it.name || it.subject || it.label || ''));
  if (Number(it.price) > 0) { const p = el('div', 'p', money(it.price)); if (Number(it.original) > Number(it.price)) p.appendChild(el('s', '', money(it.original))); box.appendChild(p); }
  const lines = [];
  const meta = [it.category, it.distance, it.rating && '★ ' + it.rating + (it.reviews ? ' (' + it.reviews + ')' : ''), it.open, it.source, it.channel, it.duration, it.time, it.meta].filter(Boolean).join(' · ');
  if (meta) lines.push(meta);
  [it.address, it.hours, it.subtitle, it.note, it.summary, it.value, it.extra, it.from, it.status].forEach((v) => { if (v && typeof v === 'string') lines.push(v); });
  if (lines.length) box.appendChild(el('div', 'd', lines.join('\n').slice(0, 400)));
  return n;
}
function cardNode(c) {
  const n = el('div', 'card');
  const items = Array.isArray(c.items) ? c.items : null;
  const title = c._title || c.title || '';
  if (c.type === 'choices' && Array.isArray(c.options)) {
    if (c.question || title) n.appendChild(el('h3', '', c.question || title));
    const o = el('div', 'opts');
    c.options.forEach((op) => { const label = typeof op === 'string' ? op : (op.label || op.title || op.value || ''); if (!label) return; const b = el('button', 'chip', label); b.type = 'button'; b.onclick = () => ask(typeof op === 'string' ? op : (op.value || label)); o.appendChild(b); });
    n.appendChild(o); return n;
  }
  if (c._phone) {
    const p = el('div', 'phone'); const box = el('div'); box.appendChild(el('div', 't', title)); if (c._detail) box.appendChild(el('div', 'd', String(c._detail).slice(0, 600)));
    p.appendChild(box); const bd = el('span', 'badge', t('onPhone')); bd.style.marginLeft = 'auto'; p.appendChild(bd); n.appendChild(p); return n;
  }
  if (items && items.length && (LIST.has(c.type) || typeof items[0] === 'object')) {
    if (title) n.appendChild(el('h3', '', title));
    const g = el('div', 'items'); items.slice(0, 24).forEach((it) => { if (it && typeof it === 'object') g.appendChild(itemNode(it, c.type)); }); n.appendChild(g); return n;
  }
  if (Array.isArray(c.rows) && c.rows.length) {
    if (title) n.appendChild(el('h3', '', title));
    const dl = el('dl', 'kv'); c.rows.slice(0, 40).forEach((r) => { const k = Array.isArray(r) ? r[0] : (r.label || r.title || ''); const v = Array.isArray(r) ? r.slice(1).join(' ') : (r.value || r.text || ''); dl.appendChild(el('dt', '', k)); dl.appendChild(el('dd', '', v)); }); n.appendChild(dl); return n;
  }
  const body = c.markdown || c.text || c.body || c.summary || c._detail || '';
  const url = safeUrl(c.url);
  if (!title && !body && !url) return null;
  if (title) n.appendChild(el('h3', '', title));
  if (body) { const d = el('div', 'cardtext'); d.innerHTML = rich(String(body).slice(0, 20000)); n.appendChild(d); }
  if (url) { const d = el('div', 'cardtext'); const a = el('a', '', c.url_label || url); a.href = url; a.target = '_blank'; a.rel = 'noopener noreferrer'; a.style.color = 'var(--ember)'; d.appendChild(a); n.appendChild(d); }
  else if (!body) n.appendChild(el('div', 'cardtext', ''));
  return n;
}
function render(toEnd) {
  const log = $('log'); if (!log) return;
  const near = toEnd || log.scrollHeight - log.scrollTop - log.clientHeight < 160;
  log.textContent = '';
  for (const m of msgs) {
    if (m.role === 'me') { const r = el('div', 'row me'); const bb = el('div', 'bubble', m.text); if (m.files && m.files.length) bb.appendChild(el('div', 'files', '📎 ' + m.files.join(', '))); r.appendChild(bb); log.appendChild(r); continue; }
    const r = el('div', 'row bot'); const im = el('img'); im.src = '/img/dot.svg'; im.alt = ''; r.appendChild(im);
    const body = el('div', 'botbody');
    if (m.status === 'run' && m.steps && m.steps.length > 1) { const ul = el('ul', 'steps'); m.steps.slice(0, -1).slice(-4).forEach((s) => ul.appendChild(el('li', '', s))); body.appendChild(ul); }
    if (m.say) { const b = el('div', 'bubble'); b.innerHTML = rich(m.say); body.appendChild(b); }
    (m.cards || []).forEach((c) => { const n = c && typeof c === 'object' ? cardNode(c) : null; if (n) body.appendChild(n); });
    if (m.status === 'run') { const s = el('div', 'status'); s.appendChild(el('i', 'spin')); s.appendChild(el('span', '', m.note || t('thinking'))); const b = el('button', '', t('stop')); b.type = 'button'; b.onclick = () => stop(m.rid); s.appendChild(b); body.appendChild(s); }
    else if (m.status === 'err') body.appendChild(el('div', 'status err', m.note || t('sendFail')));
    if (m.warn) body.appendChild(el('div', 'status err', m.warn));
    r.appendChild(body); log.appendChild(r);
  }
  $('empty').hidden = msgs.length > 0;
  if (near) log.scrollTop = log.scrollHeight;
}

// ---------- 폰과 같은 메뉴: 대화 · 해줘 · 예약 ----------
let tab = 'chat';
function setTab(x) {
  tab = x;
  document.querySelectorAll('.tab').forEach((b) => b.classList.toggle('on', b.dataset.tab === x));
  show();
  if (x === 'dolist') { if (!doData) loadDo(); else renderDo(); }
  if (x === 'plans') loadPlans();
  if (x === 'chongmu') loadCm();
  if (x === 'comms') loadCo();
}
const late = new Set();   // 답이 오지 않은 자료
const gets = new Map();   // rid → 무엇을 달라고 했는지
function get(what) {
  if (!phone) return Promise.reject(new Error('no phone'));
  const rid = hex(crypto.getRandomValues(new Uint8Array(6)));
  gets.set(rid, what); late.delete(what);
  // 9초 안에 답이 없으면(폰이 꺼져 있거나 옛 버전) 그렇게 알려 준다
  setTimeout(() => { if (gets.delete(rid)) { late.add(what); renderDo(); renderPlans(); renderCm(); renderCo(); } }, 9000);
  return sendPhone({ t: 'get', what, rid, lang });
}
function onData(p) {
  if (gets.get(p.rid) !== p.what) return;   // 내가 달라고 한 것만 받는다
  gets.delete(p.rid); late.delete(p.what);
  if (p.what === 'history' && Array.isArray(p.items)) mergeHistory(p.items);
  else if (p.what === 'dolist' && Array.isArray(p.sections)) { doData = p.sections; doLang = lang; kvSet('dolist', { lang, sections: doData }).catch(() => {}); renderDo(); }
  else if (p.what === 'schedules' && Array.isArray(p.items)) { sch = p.items; renderPlans(); }
  else if (p.what === 'ledger' && Array.isArray(p.items)) { led = { on: !!p.on, items: p.items }; renderPlans(); }
  else if (p.what === 'chongmu' && p.board) { cm = p; renderCm(); }
  else if (p.what === 'comms' && 'allowed' in p) { onCo(p); }
}

// 대화 기록: 폰의 대화를 그대로 가져와 보여 준다(폰이 기준). 지금 돌고 있는 내 부탁만 뒤에 붙인다
let lastSync = 0;
function syncHistory(force) {
  if (!phone || (!force && Date.now() - lastSync < 20000)) return;
  lastSync = Date.now(); get('history').catch(() => {});
}
function mergeHistory(items) {
  const live = []; const liveText = new Set();
  for (let i = 0; i < msgs.length; i++) { const m = msgs[i]; if (m.role === 'bot' && m.status === 'run') { const q = msgs.find((x) => x.role === 'me' && x.rid === m.rid); if (q) { live.push(q); liveText.add(q.text); } live.push(m); } }
  const out = [];
  items.forEach((h, i) => {
    const text = String(h.text || '');
    if (h.role === 'me') { if (liveText.has(text) && i >= items.length - 4) return; out.push({ role: 'me', text, ts: h.ts }); }
    else if (text || (Array.isArray(h.cards) && h.cards.length)) out.push({ role: 'bot', rid: 'h' + h.ts + '_' + i, say: text, cards: Array.isArray(h.cards) ? h.cards : [], steps: [], status: 'done' });
  });
  msgs = out.concat(live); save(); render();
}

// 해줘 목록
let doData = null, doLang = '';
function loadDo() { renderDo(); get('dolist').catch(() => {}); }
function renderDo() {
  const body = $('doBody'); if (!body) return; body.textContent = '';
  if (!doData) { body.appendChild(el('div', 'none', late.has('dolist') ? t('noData') : phoneLive === false ? t('needPhone') : t('loading'))); return; }
  const q = ($('doSearch').value || '').trim().toLowerCase(); let n = 0;
  doData.forEach((s) => {
    const its = (s.items || []).filter((i) => !q || `${i.t} ${i.s} ${i.a}`.toLowerCase().includes(q));
    if (!its.length) return;
    body.appendChild(el('h2', '', s.title || ''));
    const g = el('div', 'dogrid');
    its.forEach((i) => { n++; const b = el('button', 'do'); b.type = 'button'; b.appendChild(el('span', 'e', i.e || '•')); const d = el('span'); d.appendChild(el('b', '', i.t || '')); if (i.s) d.appendChild(el('small', '', i.s)); b.appendChild(d);
      b.onclick = () => { setTab('chat'); const inp = $('input'); inp.value = i.a || i.t || ''; inp.dispatchEvent(new Event('input')); inp.focus(); }; g.appendChild(b); });
    body.appendChild(g);
  });
  if (!n) body.appendChild(el('div', 'none', t('noDo')));
}

// 예약 작업 · 예약 모드 장부(보기)
let sch = null, led = null;
function loadPlans() { renderPlans(); get('schedules').catch(() => {}); get('ledger').catch(() => {}); }
const pad = (n) => String(n).padStart(2, '0');
function renderPlans() {
  const sb = $('schBody'), lb = $('ledBody'); if (!sb || !lb) return; sb.textContent = ''; lb.textContent = '';
  const wait = (w) => el('div', 'none', late.has(w) ? t('noData') : phoneLive === false ? t('needPhone') : t('loading'));
  if (!sch) sb.appendChild(wait('schedules'));
  else if (!sch.length) sb.appendChild(el('div', 'none', t('noSch')));
  else sch.forEach((s) => {
    const li = el('div', 'li'); const d = new Date(Number(s.next) || 0);
    const w = el('div', 'when', s.next ? `${pad(d.getMonth() + 1)}.${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}` : ''); w.appendChild(el('small', '', t({ hourly: 'hourly', daily: 'daily', weekly: 'weekly' }[s.repeat] || 'once'))); li.appendChild(w);
    li.appendChild(el('div', 'what', s.prompt || ''));
    const b = el('button', 'mini', t('runNow')); b.type = 'button'; b.onclick = () => ask(s.prompt); li.appendChild(b);
    sb.appendChild(li);
  });
  if (!led) lb.appendChild(wait('ledger'));
  else {
    if (!led.on) lb.appendChild(el('div', 'none', t('ledOff')));
    if (!led.items.length) { if (led.on) lb.appendChild(el('div', 'none', t('noLed'))); }
    else led.items.forEach((o) => {
      const li = el('div', 'li' + (o.past ? ' past' : ''));
      const w = el('div', 'when', String(o.date || '').slice(5).replace('-', '.')); w.appendChild(el('small', '', o.time || '')); li.appendChild(w);
      const what = el('div', 'what', [o.name, o.menu, Number(o.people) > 0 ? o.people + t('people') : ''].filter(Boolean).join(' · '));
      const st = { ok: 'stConfirmed', confirmed: 'stConfirmed', req: 'stPending', pending: 'stPending', cancel: 'stCancelled', cancelled: 'stCancelled', canceled: 'stCancelled' }[String(o.status || '').toLowerCase()];
      what.appendChild(el('small', '', [o.number, st ? t(st) : o.status, o.note].filter(Boolean).join(' · '))); li.appendChild(what);
      lb.appendChild(li);
    });
  }
}

// ---------- 전화·문자: 폰에서 이 PC 를 허용하면 문자를 읽고 바로 보내고, AI 전화를 건다 ----------
let co = null, coThread = '', coNew = { to: '', text: '' }, coStat = null, coTimer = 0;
function coReq(op, extra) {
  if (!phone) return Promise.reject(new Error('no phone'));
  const rid = hex(crypto.getRandomValues(new Uint8Array(6)));
  gets.set(rid, 'comms'); late.delete('comms');
  setTimeout(() => { if (gets.delete(rid)) { late.add('comms'); renderCo(); } }, 12000);
  return sendPhone({ t: 'comms', op, rid, lang, thread: coThread, ...(extra || {}) });
}
function loadCo() { renderCo(); coReq('list').catch(() => {}); clearInterval(coTimer); coTimer = setInterval(() => { if (tab === 'comms' && phone && !document.hidden && co && co.allowed) coReq('list').catch(() => {}); else if (tab !== 'comms') clearInterval(coTimer); }, 12000); }
function onCo(p) {
  if (p.act) coStat = { ok: !!p.act.ok, msg: String(p.act.msg || '') };
  else if (co && !!co.allowed !== !!p.allowed) coStat = null;   // 허용이 켜지거나 꺼지면 옛 안내는 지운다
  co = p; renderCo();
}
const coTime = (ms) => { const d = new Date(Number(ms) || 0); return `${pad(d.getMonth() + 1)}.${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`; };
/** 허용된 PC: 확인을 한 번 받고 바로 보낸다. 아니면 부탁으로 넘겨 폰의 승인 카드를 거친다 */
function coSms(to, text, who) {
  to = String(to || '').trim(); text = String(text || '').trim(); if (!to || !text) return false;
  if (!co || !co.allowed) { setTab('chat'); ask(t('coAskSms').replace('{to}', to).replace('{text}', text)); return true; }
  if (!confirm(t('coConfirmSms').replace('{to}', who || to) + '\n\n' + text)) return false;
  coStat = { ok: true, msg: t('coSending') }; coReq('sms', { to, text, who: who || '' }).catch(onSendError); renderCo(); return true;
}
function coCall(to, text, op) {
  to = String(to || '').trim(); text = String(text || '').trim(); if (!to || (op === 'aicall' && !text)) return false;
  if (!co || !co.allowed) { setTab('chat'); ask(t('coAskCall').replace('{to}', to).replace('{text}', text)); return true; }
  if (op === 'aicall' && !confirm(t('coConfirmCall').replace('{to}', to) + '\n\n' + text)) return false;
  coStat = { ok: true, msg: t('coSending') }; coReq(op, { to, text }).catch(onSendError); renderCo(); return true;
}
function renderCo() {
  const body = $('coBody'); if (!body) return;
  // 글을 쓰는 중이면 다시 그리지 않는다(쓰던 글이 지워지지 않게)
  const a = document.activeElement; if (a && body.contains(a) && /INPUT|TEXTAREA/.test(a.tagName) && co && body.dataset.thread === coThread && body.dataset.allowed === String(!!co.allowed)) {
    const st = body.querySelector('.costat'); if (st && coStat) { st.textContent = coStat.msg; st.className = 'costat' + (coStat.ok ? '' : ' err'); } return; }
  body.textContent = '';
  if (!co) { body.appendChild(el('div', 'none', late.has('comms') ? t('noData') : phoneLive === false ? t('needPhone') : t('loading'))); return; }
  body.dataset.thread = coThread; body.dataset.allowed = String(!!co.allowed);
  if (!co.allowed) { const n = el('div', 'conote'); n.appendChild(el('b', '', t('coOff'))); n.appendChild(el('div', '', t('coHow'))); n.appendChild(el('div', '', t('coAsk'))); const rq = el('button', 'cmgo', t('coReq')); rq.type = 'button'; rq.style.marginTop = '10px'; rq.onclick = () => { coStat = { ok: true, msg: t('coReqSent') }; coReq('request').catch(onSendError); renderCo(); }; n.appendChild(rq); body.appendChild(n); }
  const stat = el('div', 'costat' + (coStat && !coStat.ok ? ' err' : ''), coStat ? coStat.msg : '');
  // 전화
  body.appendChild(el('h2', '', t('coCall')));
  const cf = el('form', 'cocall'); const cn = document.createElement('input'); cn.className = 'cofield'; cn.placeholder = t('coTo'); cn.inputMode = 'tel'; cn.maxLength = 30;
  const cg = document.createElement('input'); cg.className = 'cofield'; cg.placeholder = t('coGoal'); cg.maxLength = 400;
  const ai = el('button', 'cmgo' + (co.canCall ? ' soft' : ''), t('coAi')); ai.type = 'submit'; const dl = el('button', 'cmgo soft', t('coDial')); dl.type = 'button'; const cl = el('button', 'cmgo', t('coCallNow')); cl.type = 'button';
  cl.onclick = () => { const to = cn.value.trim(); if (!to) return; if (!confirm(t('coConfirmDial').replace('{to}', to))) return; coStat = { ok: true, msg: t('coSending') }; coReq('call', { to }).catch(onSendError); renderCo(); };
  cf.onsubmit = (e) => { e.preventDefault(); if (coCall(cn.value, cg.value, 'aicall')) { cg.value = ''; } };
  dl.onclick = () => { coCall(cn.value, cg.value || t('coDial'), 'dial'); };
  cf.appendChild(cn); cf.appendChild(cg); if (co.allowed && co.canCall) cf.appendChild(cl); cf.appendChild(ai); if (co.allowed && !co.canCall) cf.appendChild(dl); body.appendChild(cf);
  if (co.allowed && !co.aitel) body.appendChild(el('div', 'none', t('coNoAi')));
  body.appendChild(stat);
  // 문자
  body.appendChild(el('h2', '', t('coSms')));
  const grid = el('div', 'cogrid'); const left = el('div', 'cothreads'); const right = el('div', 'coconv');
  const nb = el('button', 'cothread' + (coThread === '' ? ' on' : '')); nb.type = 'button'; nb.appendChild(el('b', '', '＋ ' + t('coNew'))); nb.onclick = () => { coThread = ''; renderCo(); }; left.appendChild(nb);
  const ths = Array.isArray(co.threads) ? co.threads : [];
  if (co.allowed && !co.canRead) left.appendChild(el('div', 'none', t('coNoRead')));
  else if (co.allowed && !ths.length) left.appendChild(el('div', 'none', t('coNoThreads')));
  ths.forEach((x) => { const b = el('button', 'cothread' + (x.key === coThread ? ' on' : '')); b.type = 'button'; const h = el('b', '', x.name || x.addr); if (x.unread > 0) h.appendChild(el('i', '', String(x.unread))); b.appendChild(h);
    b.appendChild(el('small', '', (x.mine ? '→ ' : '') + (x.last || ''))); b.onclick = () => { coThread = x.key; renderCo(); coReq('thread').catch(() => {}); }; left.appendChild(b); });
  const cur = ths.find((x) => x.key === coThread);
  const head = el('div', 'cohead', cur ? (cur.name || cur.addr) : t('coNew')); if (cur && cur.name) head.appendChild(el('small', '', cur.addr)); right.appendChild(head);
  const box = el('div', 'comsgs');
  if (cur && co.thread === coThread && Array.isArray(co.msgs)) co.msgs.forEach((m) => { const n = el('div', 'comsg' + (m.mine ? ' me' : ''), m.body); n.appendChild(el('small', '', coTime(m.at))); box.appendChild(n); });
  else if (cur) box.appendChild(el('div', 'none', t('loading')));
  else { const to = document.createElement('input'); to.className = 'cofield'; to.placeholder = t('coTo'); to.inputMode = 'tel'; to.maxLength = 30; to.value = coNew.to; to.oninput = () => { coNew.to = to.value; }; to.id = 'coTo'; to.style.flex = 'none'; box.appendChild(to); if (co.allowed) box.appendChild(el('div', 'none', t('coPick'))); }
  right.appendChild(box);
  const sf = el('form', 'cosend'); const ta = document.createElement('textarea'); ta.rows = 2; ta.placeholder = t('coText'); ta.maxLength = 2000; if (!cur) { ta.value = coNew.text; ta.oninput = () => { coNew.text = ta.value; }; }
  const sb = el('button', 'cmgo', co.allowed ? t('coSend') : t('coViaPhone')); sb.type = 'submit';
  const fire = () => { const to = cur ? cur.addr : ($('coTo') ? $('coTo').value : ''); if (coSms(to, ta.value, cur ? cur.name : '')) { ta.value = ''; if (!cur) coNew = { to: '', text: '' }; } };
  sf.onsubmit = (e) => { e.preventDefault(); fire(); };
  ta.onkeydown = (e) => { if (e.key === 'Enter' && (e.metaKey || e.ctrlKey)) { e.preventDefault(); fire(); } };
  sf.appendChild(ta); sf.appendChild(sb); right.appendChild(sf);
  grid.appendChild(left); grid.appendChild(right); body.appendChild(grid);
  box.scrollTop = box.scrollHeight;
  // 폰의 통화 기록(누르면 그 번호가 위 칸에 들어간다)
  if (co.allowed && Array.isArray(co.log)) { body.appendChild(el('h2', '', t('coLog'))); const l = el('div', 'cmlist'); if (!co.log.length) l.appendChild(el('div', 'none', t('coNoCalls')));
    co.log.slice(0, 12).forEach((c) => { const n = el('div', 'cmitem'); n.appendChild(el('span', '', ({ out: '↗ ', in: '↙ ', missed: '✕ ' }[c.type] || '') + (c.name || c.to || ''))); n.appendChild(el('small', '', (c.name ? c.to + ' · ' : '') + coTime(c.at) + (c.sec ? ' · ' + Math.floor(c.sec / 60) + ':' + pad(c.sec % 60) : '')));
      const b = el('button', '', t('coUse')); b.type = 'button'; b.onclick = () => { cn.value = c.to || ''; cn.focus(); scrollTo(0, 0); }; n.appendChild(b); l.appendChild(n); });
    body.appendChild(l); }
  // AI 전화 기록
  if (co.allowed) { body.appendChild(el('h2', '', t('coCalls'))); const l = el('div', 'cmlist'); const cs = Array.isArray(co.calls) ? co.calls : [];
    if (!cs.length) l.appendChild(el('div', 'none', t('coNoCalls')));
    cs.forEach((c) => { const n = el('div', 'cmitem'); const sp = el('span', '', (c.who || c.to || '') + ' · ' + (c.goal || '')); n.appendChild(sp); n.appendChild(el('small', '', c.at || '')); l.appendChild(n); });
    body.appendChild(l); }
}

// ---------- 김치총무: 3D 방 여섯 개로 한눈에 보고, PC 에서 조작한다 ----------
let cm = null, cmRoom = 'command', cmTimer = 0;
const CM_ROOMS = ['command', 'plan', 'shop', 'link', 'lounge', 'archive', 'check'];
const CM_NAME = { command: 'cmCommand', plan: 'cmPlan', shop: 'cmShop', link: 'cmLink', lounge: 'cmLounge', archive: 'cmArchive', check: 'cmCheck' };
function loadCm() { renderCm(); get('chongmu').catch(() => {}); clearInterval(cmTimer); cmTimer = setInterval(() => { if (tab === 'chongmu' && phone && !document.hidden) get('chongmu').catch(() => {}); else if (tab !== 'chongmu') clearInterval(cmTimer); }, 15000); }
/** 폰의 총무 자료를 바꾸는 조작(내 상태·메모·할 일 끝내기·그만). 폰이 바꾼 뒤 새 자료를 돌려준다 */
function cmDo(op, extra) {
  if (!phone) return;
  const rid = hex(crypto.getRandomValues(new Uint8Array(6)));
  gets.set(rid, 'chongmu'); setTimeout(() => gets.delete(rid), 9000);
  sendPhone({ t: 'cm', op, rid, lang, ...(extra || {}) }).catch(onSendError);
}
function cmBadge(room) {
  const b = cm.board, c = cm.checks;
  if (room === 'command') return [cm.working ? '●' : '', cm.working];
  if (room === 'plan') return [b.tasks + b.schedules + (b.goals || 0), b.tasks > 0];
  if (room === 'shop') return [(b.price || 0) + (b.receipts || 0), false];
  if (room === 'link') return [b.connected, !c.ai];
  if (room === 'lounge') return [b.unread > 0 ? b.unread : b.friends, b.unread > 0];
  if (room === 'archive') return [b.memories + b.meetings + b.attachments, false];
  return [c.off > 0 ? c.off : '✓', c.off > 0];
}
function cmFloats(room) {
  const b = cm.board, c = cm.checks;
  if (room === 'plan') return [[b.tasks, t('cmTasks')], [b.schedules, t('cmSch')], [b.goals || 0, t('cmGoals')]];
  if (room === 'shop') return [[b.price || 0, t('cmPrice')], [b.receipts || 0, t('cmReceipts')]];
  if (room === 'link') return [[b.connected, t('cmConn')], [c.ai ? '✓' : '!', t('cmAi')], [b.pcs, t('cmPcs')]];
  if (room === 'lounge') return [[b.friends, t('cmFriends')], [cm.memos.length, t('cmMemo')]];
  if (room === 'archive') return [[b.memories, t('cmMem')], [b.meetings, t('cmMeet')], [b.attachments, t('cmAtt')]];
  if (room === 'check') return [[c.off > 0 ? c.off : '✓', t(c.off > 0 ? 'cmOff' : 'cmOn')]];
  return [];
}
/** 방을 3D 로 놓는다: 고른 방은 가운데 크게 정면, 양옆 방은 뒤로 물러나 돌아선다 */
function cmPlace() {
  const stage = $('cmStage'); const sel = CM_ROOMS.indexOf(cmRoom);
  [...stage.children].forEach((n, i) => {
    const N = CM_ROOMS.length; let d = i - sel; if (d > N / 2) d -= N; if (d < -N / 2) d += N;   // 양옆으로 고르게(돌아가는 진열대)
    const a = Math.abs(d); const step = Math.min(stage.clientWidth * 0.27, 250);
    n.style.transform = `translateX(${d * step}px) translateZ(${-a * 190}px) rotateY(${-d * 34}deg) scale(${1 - Math.min(a, 2) * 0.06})`;
    n.style.opacity = a > 2 ? '0' : String(1 - a * 0.32); n.style.zIndex = String(10 - a); n.style.filter = a ? `brightness(${1 - a * 0.22})` : 'none';
    n.style.pointerEvents = a > 2 ? 'none' : 'auto'; n.setAttribute('aria-current', a ? 'false' : 'true');
  });
}
function renderCm() {
  const stage = $('cmStage'), chips = $('cmChips'), panel = $('cmPanel'), st = $('cmState'); if (!stage) return;
  if (!cm) { stage.textContent = ''; chips.textContent = ''; st.textContent = ''; st.className = 'cmstate'; panel.textContent = '';
    panel.appendChild(el('div', 'none', late.has('chongmu') ? t('noData') : phoneLive === false ? t('needPhone') : t('loading'))); return; }
  st.textContent = t(cm.working ? 'cmWorking' : 'cmIdle'); st.className = 'cmstate' + (cm.working ? ' on' : '');
  // 방(처음 한 번만 만들고, 그 뒤로는 숫자만 바꾼다 → 넘기는 움직임이 끊기지 않게)
  if (stage.children.length !== CM_ROOMS.length) {
    stage.textContent = '';
    CM_ROOMS.forEach((r) => { const b = el('button', 'cmroom'); b.type = 'button'; b.dataset.room = r;
      const im = document.createElement('img'); im.src = `/img/cm/${r}.webp`; im.alt = ''; im.draggable = false; b.appendChild(im);
      b.onclick = () => { cmRoom = r; renderCm(); };
      // 마우스를 올리면 그쪽으로 기울어 입체로 보이게
      b.onpointermove = (e) => { if (r !== cmRoom) return; const q = b.getBoundingClientRect(); im.style.transform = `rotateY(${((e.clientX - q.left) / q.width - .5) * 26}deg) rotateX(${(.5 - (e.clientY - q.top) / q.height) * 22}deg)`; };
      b.onpointerleave = () => { im.style.transform = ''; };
      stage.appendChild(b); });
  }
  [...stage.children].forEach((b) => { const r = b.dataset.room; b.title = t(CM_NAME[r]); b.setAttribute('aria-label', `${t(CM_NAME[r])} ${cmBadge(r)[0]}`);
    b.classList.toggle('work', r === 'command' && !!cm.working);
    b.querySelectorAll('.cmfloat').forEach((n) => n.remove());
    cmFloats(r).forEach(([v, name]) => { const f = el('span', 'cmfloat', String(v)); f.appendChild(el('small', '', name)); b.appendChild(f); }); });
  cmPlace();
  chips.textContent = '';
  CM_ROOMS.forEach((r) => { const [v, hot] = cmBadge(r); const c = el('button', 'cmchip' + (r === cmRoom ? ' on' : ''), t(CM_NAME[r])); c.type = 'button';
    if (v !== '') c.appendChild(el('b', hot ? 'hot' : '', String(v))); c.onclick = () => { cmRoom = r; renderCm(); }; chips.appendChild(c); });
  // 고른 방의 조작 칸(입력 중이면 다시 그리지 않는다)
  const active = document.activeElement; if (active && panel.contains(active) && active.tagName === 'INPUT' && panel.dataset.room === cmRoom) return;
  panel.textContent = ''; panel.dataset.room = cmRoom; panel.style.animation = 'none'; void panel.offsetWidth; panel.style.animation = '';
  const b = cm.board, c = cm.checks;
  const tile = (v, name, go, dim) => { const n = el(go ? 'button' : 'div', 'cmtile'); if (go) { n.type = 'button'; n.onclick = go; } n.appendChild(el('b', dim ? 'dim' : '', String(v))); n.appendChild(el('span', '', name)); return n; };
  const tiles = (list) => { const g = el('div', 'cmtiles'); list.forEach((x) => g.appendChild(x)); panel.appendChild(g); };
  const row = (ph, btn, go, cls) => { const r = el('form', 'cmrow'); const i = document.createElement('input'); i.placeholder = ph; i.maxLength = 300; r.appendChild(i);
    const s = el('button', 'cmgo' + (cls ? ' ' + cls : ''), btn); s.type = 'submit'; r.appendChild(s); r.onsubmit = (e) => { e.preventDefault(); const v = i.value.trim(); if (v) { go(v); i.value = ''; i.blur(); } }; panel.appendChild(r); return i; };
  panel.appendChild(el('h2', '', t(CM_NAME[cmRoom])));
  if (cmRoom === 'command') {
    row(t('cmAsk'), t('cmSend'), (v) => { setTab('chat'); ask(v); });
    if (cm.working) { const n = el('div', 'cmnow'); n.appendChild(el('span', '', cm.step || t('cmWorking'))); const s = el('button', 'cmgo soft', t('cmStop')); s.type = 'button'; s.onclick = () => cmDo('stop'); n.appendChild(s); panel.appendChild(n); }
    const presets = ['cmFocus', 'cmMeeting', 'cmMoving', 'cmRest'].map((k) => t(k));
    const box = el('div', 'cmst');
    presets.concat(cm.status && !presets.includes(cm.status) ? [cm.status] : []).forEach((s) => { const x = el('button', s === cm.status ? 'on' : '', s); x.type = 'button'; x.onclick = () => cmDo('status', { text: s === cm.status ? '' : s }); box.appendChild(x); });
    panel.appendChild(box);
    const i = row(t('cmStatusPh'), t('cmSet'), (v) => cmDo('status', { text: v }), 'soft'); i.maxLength = 60; i.parentNode.style.marginTop = '12px';
  } else if (cmRoom === 'plan') {
    tiles([tile(b.tasks, t('cmTasks'), null, !b.tasks), tile(b.schedules, t('cmSch'), () => setTab('plans'), !b.schedules), tile(b.goals || 0, t('cmGoals'), () => { setTab('chat'); ask(t('cmAskGoals')); }, !b.goals), tile(t(b.booking ? 'cmOn' : 'cmOff'), t('cmBooking'), () => setTab('plans'), !b.booking)]);
    panel.appendChild(el('h2', '', t('cmTasks')));
    const l = el('div', 'cmlist'); if (!cm.tasks.length) l.appendChild(el('div', 'none', t('cmNoTasks')));
    cm.tasks.forEach((x) => { const n = el('div', 'cmitem'); n.appendChild(el('span', '', x.text)); if (x.due) n.appendChild(el('small', '', x.due)); const d = el('button', '', t('cmDone')); d.type = 'button'; d.onclick = () => cmDo('task_done', { id: x.id }); n.appendChild(d); l.appendChild(n); });
    panel.appendChild(l);
  } else if (cmRoom === 'shop') {
    const go = (k) => () => { setTab('chat'); ask(t(k)); };
    row(t('cmShopPh'), t('cmLowest'), (v) => { setTab('chat'); ask(t('cmAskLowest').replace('{x}', v)); });
    const g = el('div'); g.style.height = '12px'; panel.appendChild(g);
    tiles([tile(b.price || 0, t('cmPrice'), go('cmAskPrice'), !b.price), tile('›', t('cmOrders'), go('cmAskOrders'), true), tile('›', t('cmReorder'), go('cmAskReorder'), true),
      tile(b.receipts || 0, t('cmReceipts'), go('cmAskReceipts'), !b.receipts), tile(Number(b.spent || 0).toLocaleString('ko-KR'), t('cmSpent'), go('cmAskSpent'), !b.spent), tile(b.connected, t('cmMalls'), null, !b.connected)]);
  } else if (cmRoom === 'link') {
    tiles([tile(b.connected, t('cmConn'), null, !b.connected), tile(c.ai ? (c.aiLabel || '✓') : t('cmNeed'), t('cmAi'), null, !c.ai), tile(b.pcs, t('cmPcs'), null, !b.pcs)]);
  } else if (cmRoom === 'lounge') {
    tiles([tile(b.unread > 0 ? `${b.friends}·${b.unread}` : b.friends, t('cmFriends'), null, !b.friends)]);
    panel.appendChild(el('h2', '', t('cmMemo')));
    row(t('cmMemoPh'), t('cmAdd'), (v) => cmDo('memo_add', { text: v }), 'soft');
    const l = el('div', 'cmlist'); if (!cm.memos.length) l.appendChild(el('div', 'none', t('cmNoMemo')));
    cm.memos.forEach((m) => { const n = el('div', 'cmitem'); n.appendChild(el('span', '', m.text));
      [[t('cmSend'), () => { setTab('chat'); ask(m.text); }], [t('cmToTask'), () => cmDo('memo_task', { id: m.id })], [t('cmDel'), () => cmDo('memo_del', { id: m.id })]].forEach(([name, go]) => { const x = el('button', '', name); x.type = 'button'; x.onclick = go; n.appendChild(x); });
      l.appendChild(n); });
    panel.appendChild(l);
  } else if (cmRoom === 'archive') {
    tiles([tile(b.memories, t('cmMem'), null, !b.memories), tile(b.meetings, t('cmMeet'), null, !b.meetings), tile(b.attachments, t('cmAtt'), null, !b.attachments)]);
  } else {
    const box = el('div', 'cmbox');
    const line = (name, ok, val) => { const n = el('div', 'cmcheck'); n.appendChild(el('span', '', name)); n.appendChild(el('b', ok ? '' : 'off', val != null ? val : t(ok ? 'cmOn' : 'cmOff'))); box.appendChild(n); };
    line(t('cmAi'), c.ai, c.ai ? c.aiLabel : t('cmNeed')); line(t('cmNotif'), c.notif); if ('ontime' in c) line(t('cmOntime'), c.ontime); line(t('cmSms'), c.sms); line(t('cmListen'), c.listen); line(t('cmVer'), true, cm.version || '');
    panel.appendChild(box); if (c.off > 0) panel.appendChild(el('div', 'none', t('cmFix')));
  }
}

// 사진·파일 붙이기: 사진은 이 PC 에서 줄여서, 그 밖의 파일은 600KB 까지
let atts = [];
const bytesToB64 = (buf) => b64(new Uint8Array(buf));
async function shrink(file) {
  const bmp = await createImageBitmap(file);
  let q = 0.82, side = 1600, out = null;
  for (let i = 0; i < 4; i++) {
    const k = Math.min(1, side / Math.max(bmp.width, bmp.height));
    const c = document.createElement('canvas'); c.width = Math.max(1, Math.round(bmp.width * k)); c.height = Math.max(1, Math.round(bmp.height * k));
    const g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, c.width, c.height); g.drawImage(bmp, 0, 0, c.width, c.height);
    out = await new Promise((r) => c.toBlob(r, 'image/jpeg', q));
    if (out && out.size <= 560000) break;
    side = Math.round(side * 0.75); q -= 0.08;
  }
  return out;
}
async function addFiles(list) {
  for (const f of list) {
    if (atts.length >= 3) { alert(t('maxFiles')); break; }
    try {
      if (/^image\//.test(f.type)) {
        const blob = await shrink(f); if (!blob || blob.size > 600000) { alert(t('tooBig')); continue; }
        atts.push({ name: (f.name || 'photo').replace(/\.[^.]+$/, '') + '.jpg', mime: 'image/jpeg', b64: bytesToB64(await blob.arrayBuffer()), url: URL.createObjectURL(blob) });
      } else {
        const mime = f.type === 'application/pdf' || /\.pdf$/i.test(f.name) ? 'application/pdf' : (f.type === 'text/csv' || /\.csv$/i.test(f.name)) ? 'text/csv' : (f.type === 'text/plain' || /\.txt$/i.test(f.name)) ? 'text/plain' : '';
        if (!mime) { alert(t('badType')); continue; }
        if (f.size > 600000) { alert(t('tooBig')); continue; }
        atts.push({ name: f.name || 'file', mime, b64: bytesToB64(await f.arrayBuffer()) });
      }
    } catch { alert(t('badType')); }
  }
  paintAtts();
}
function paintAtts() {
  const box = $('atts'); if (!box) return; box.textContent = ''; box.hidden = !atts.length;
  atts.forEach((a, i) => { const n = el('div', 'att'); if (a.url) { const im = el('img'); im.src = a.url; im.alt = ''; n.appendChild(im); } n.appendChild(el('span', '', a.name)); const x = el('button', '', '×'); x.type = 'button'; x.onclick = () => { atts.splice(i, 1); paintAtts(); }; n.appendChild(x); box.appendChild(n); });
}

// 말로 하기: 브라우저의 음성 받아쓰기(되는 브라우저에서만 단추가 보인다)
let rec = null;
function setupMic() {
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition; const btn = $('mic'); if (!SR) return;
  btn.hidden = false;
  btn.onclick = () => {
    if (rec) { rec.stop(); return; }
    const r = new SR(); rec = r; const inp = $('input'); const base = inp.value ? inp.value.replace(/\s*$/, ' ') : '';
    r.lang = { ko: 'ko-KR', en: 'en-US', ja: 'ja-JP', 'zh-CN': 'zh-CN', 'zh-TW': 'zh-TW' }[lang] || 'ko-KR'; r.interimResults = true; r.continuous = false;
    r.onresult = (e) => { let s = ''; for (const x of e.results) s += x[0].transcript; inp.value = base + s; inp.dispatchEvent(new Event('input')); };
    r.onend = r.onerror = () => { rec = null; btn.classList.remove('rec'); inp.placeholder = t('placeholder'); inp.focus(); };
    btn.classList.add('rec'); inp.placeholder = t('listening');
    try { r.start(); } catch { rec = null; btn.classList.remove('rec'); }
  };
}

// ---------- 시작 ----------
async function boot() {
  lang = pickLang(); applyLang();
  $('lang').onchange = (e) => { lang = e.target.value; try { localStorage.setItem('lang', lang); } catch {} applyLang(); };
  const q = new URLSearchParams(location.search);
  if (/Android|iPhone|iPad/i.test(navigator.userAgent) && q.get('c')) {
    $('openApp').href = 'kimchidot://pc';   // 연결 값은 넘기지 않는다: 앱의 PC에서 쓰기 화면만 열고, 짝짓기는 그 화면의 QR 찍기로만
    show(); return;
  }
  $('unlink').onclick = () => unlink(false);
  $('clear').onclick = () => { if (confirm(t('clearAsk'))) { msgs = msgs.filter((m) => m.role === 'bot' && m.status === 'run'); msgs = []; save(); render(true); } };
  $('newqr').onclick = newInvite;
  document.querySelectorAll('.tab').forEach((b) => { b.onclick = () => setTab(b.dataset.tab); });
  $('doSearch').addEventListener('input', renderDo);
  $('plansReload').onclick = loadPlans;
  $('cmReload').onclick = loadCm;
  $('coReload').onclick = loadCo;
  addEventListener('resize', () => { if (tab === 'chongmu' && cm) cmPlace(); });
  // 김치총무: ← → 로 방 넘기기(글을 쓰는 중에는 아님)
  addEventListener('keydown', (e) => { if (tab !== 'chongmu' || !cm || /INPUT|TEXTAREA|SELECT/.test((e.target && e.target.tagName) || '')) return;
    const d = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0; if (!d) return;
    cmRoom = CM_ROOMS[(CM_ROOMS.indexOf(cmRoom) + d + CM_ROOMS.length) % CM_ROOMS.length]; renderCm(); });
  $('attach').onclick = () => $('file').click();
  $('file').onchange = (e) => { addFiles([...e.target.files]); e.target.value = ''; };
  const chat = $('chat');
  chat.addEventListener('dragover', (e) => { if (e.dataTransfer && [...e.dataTransfer.types].includes('Files')) { e.preventDefault(); chat.classList.add('drop'); } });
  chat.addEventListener('dragleave', () => chat.classList.remove('drop'));
  chat.addEventListener('drop', (e) => { chat.classList.remove('drop'); if (e.dataTransfer && e.dataTransfer.files.length) { e.preventDefault(); addFiles([...e.dataTransfer.files]); } });
  $('input').addEventListener('paste', (e) => { const fs = [...(e.clipboardData ? e.clipboardData.files : [])]; if (fs.length) { e.preventDefault(); addFiles(fs); } });
  setupMic();
  const input = $('input');
  const grow = () => { input.style.height = 'auto'; input.style.height = Math.min(input.scrollHeight, 160) + 'px'; };
  input.addEventListener('input', grow);
  input.addEventListener('keydown', (e) => { if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) { e.preventDefault(); $('form').requestSubmit(); } });
  $('form').addEventListener('submit', (e) => { e.preventDefault(); const v = input.value; input.value = ''; grow(); ask(v); });
  try {
    await ensureMe();
    phone = (await kvGet('phone')) || null;
    msgs = (await kvGet('msgs')) || [];
    const savedDo = await kvGet('dolist').catch(() => null); if (savedDo && savedDo.lang === lang && Array.isArray(savedDo.sections)) { doData = savedDo.sections; doLang = lang; }
    // 새로 고침으로 끊긴 진행 표시는 정리
    msgs.forEach((m) => { if (m.role === 'bot' && m.status === 'run') { m.status = m.say ? 'done' : 'err'; if (!m.say) m.note = t('timeout'); } });
    show();
    await connect();
    if (!phone) await newInvite();
  } catch (e) { $('qrmsg').textContent = t('qrFail'); }
}
boot();
})();
