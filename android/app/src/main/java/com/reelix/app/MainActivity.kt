package com.reelix.app

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {
    companion object {
        private const val GRID_PAGE = 60
    }


    lateinit var prefs: Prefs
    lateinit var api: Api
    lateinit var loader: ImageLoader
    lateinit var player: ExoPlayer
    lateinit var adapter: PageAdapter

    lateinit var pager: ViewPager2
    lateinit var stage: FrameLayout
    lateinit var rail: LinearLayout
    lateinit var railMore: LinearLayout
    lateinit var btnMore: LinearLayout
    lateinit var btnRotate: LinearLayout
    lateinit var metaDate: TextView
    lateinit var metaTitle: TextView
    lateinit var bar: FrameLayout
    lateinit var barFill: View
    lateinit var pulse: ImageView
    lateinit var gtip: TextView
    lateinit var hintText: TextView
    lateinit var favIcon: ImageView
    lateinit var favLabel: TextView
    lateinit var muteIcon: ImageView
    lateinit var muteLabel: TextView
    lateinit var speedLabel: TextView
    lateinit var fitLabel: TextView
    lateinit var gridPanel: LinearLayout
    lateinit var gridTitle: TextView
    lateinit var gridCount: TextView
    lateinit var gridView: RecyclerView
    lateinit var searchPanel: LinearLayout
    lateinit var searchInput: EditText
    lateinit var searchView: RecyclerView
    lateinit var searchEmpty: TextView
    lateinit var minePanel: ScrollView
    lateinit var mineInner: LinearLayout
    lateinit var tabbar: LinearLayout
    lateinit var toastView: TextView

    var deck: MutableList<Video> = mutableListOf()
    var homeDeck: MutableList<Video> = mutableListOf()
    var favDeck: MutableList<Video> = mutableListOf()
    var gridItems: MutableList<Video> = mutableListOf()
    var index = 0
    var homeIndex = 0
    var favIndex = 0
    var tab = "home"
    var viewMode = "feed"
    var muted = true
    var startMute = true
    var speed = 1f
    var fit = "cover"
    var singleLoop = false
    var autoTranscode = false
    var theme = "dark"
    var folderNames: List<Pair<String, Int>> = emptyList()
    var swipeMode = "vertical"
    var busy = false
    var transcodeTried = false
    var videoLandscape = false
    var gridTab = ""
    private var gridSeq = 0
    var gridTotal = 0
    var gridOffset = 0
    var gridSeed = ""
    private var gridLoading = false
    private var gridMore = false
    var searchItems: List<Video> = emptyList()

    val favCache = HashSet<String>()

    var cardAdapter: CardAdapter? = null
    var searchAdapter: CardAdapter? = null

    private val handler = Handler(Looper.getMainLooper())
    private val audioCheck = Runnable { checkAudio() }
    private var currentPath: String? = null
    private var lastReport = 0L
    private var edgeMode = 0
    private var startInRail = false
    private var startInBar = false
    private var adjusting = false
    private var seekDragging = false
    private var seekStartRatio = 0f
    private var seekTargetRatio = 0f
    private var swiping = false
    private var swipeLock = false
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragDx = 0f
    private var dragDy = 0f
    private var pendingSeek = 0L
    private var pendingPath: String? = null
    private var autoSkip = 0
    private var loadSeq = 0
    private var switchingDeck = false
    private var playedIndex = -1
    private var endRetry = 0
    private var lastEndAt = 0L
    private var velocity: android.view.VelocityTracker? = null
    var brightValue = 0.5f
    var volumeValue = 1f
    private var gesture: GestureDetector? = null
    private var longPressed = false
    private var speedBeforeHold = 1f
    private var gtipTask: Runnable? = null
    private var toastTask: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        prefs = Prefs(this)
        api = Api(prefs)
        loader = ImageLoader(api.media)
        muted = prefs.startMute
        speed = prefs.speed
        fit = prefs.fit
        singleLoop = prefs.loopSingle
        autoTranscode = prefs.autoTranscode
        theme = prefs.theme
        volumeValue = prefs.volume
        brightValue = readBrightness()

        bindViews()
        initPlayer()
        initPager()
        initRail()
        initTabs()
        initGrid()
        initSearch()
        initGesture()
        applyThemeChrome()
        applyFitToViews()
        updateRailState()
        startTicker()
        loadAll()
    }

    private fun bindViews() {
        pager = findViewById(R.id.pager)
        stage = findViewById(R.id.stage)
        rail = findViewById(R.id.rail)
        railMore = findViewById(R.id.railMore)
        btnMore = findViewById(R.id.btnMore)
        btnRotate = findViewById(R.id.btnRotate)
        metaDate = findViewById(R.id.metaDate)
        metaTitle = findViewById(R.id.metaTitle)
        bar = findViewById(R.id.bar)
        barFill = findViewById(R.id.barFill)
        pulse = findViewById(R.id.pulse)
        gtip = findViewById(R.id.gtip)
        hintText = findViewById(R.id.hintText)
        favIcon = findViewById(R.id.favIcon)
        favLabel = findViewById(R.id.favLabel)
        muteIcon = findViewById(R.id.muteIcon)
        muteLabel = findViewById(R.id.muteLabel)
        speedLabel = findViewById(R.id.speedLabel)
        fitLabel = findViewById(R.id.fitLabel)
        gridPanel = findViewById(R.id.gridPanel)
        gridTitle = findViewById(R.id.gridTitle)
        gridCount = findViewById(R.id.gridCount)
        gridView = findViewById(R.id.gridView)
        searchPanel = findViewById(R.id.searchPanel)
        searchInput = findViewById(R.id.searchInput)
        searchView = findViewById(R.id.searchView)
        searchEmpty = findViewById(R.id.searchEmpty)
        minePanel = findViewById(R.id.minePanel)
        mineInner = findViewById(R.id.mineInner)
        tabbar = findViewById(R.id.tabbar)
        toastView = findViewById(R.id.toast)
        applyChromeMargins()
        refreshRotate()
    }

    private fun px(v: Int): Int = (resources.displayMetrics.density * v).toInt()

    fun refreshRotate() {
        val show = videoLandscape || isLandscape()
        btnRotate.visibility = if (show) View.VISIBLE else View.GONE
    }

    fun applyChromeMargins() {
        val land = isLandscape()
        val stageLp = stage.layoutParams as FrameLayout.LayoutParams
        stageLp.bottomMargin = 0
        stage.layoutParams = stageLp
        tabbar.visibility = if (land) View.GONE else View.VISIBLE
        listOf(gridPanel, searchPanel, minePanel).forEach { p ->
            val lp = p.layoutParams as FrameLayout.LayoutParams
            lp.bottomMargin = 0
            p.setPadding(p.paddingLeft, p.paddingTop, p.paddingRight, px(if (land) 8 else 56))
            p.layoutParams = lp
        }
        val railLp = rail.layoutParams as FrameLayout.LayoutParams
        railLp.bottomMargin = px(if (land) 12 else 64)
        rail.layoutParams = railLp
        val metaView = findViewById<LinearLayout>(R.id.meta)
        val metaLp = metaView.layoutParams as FrameLayout.LayoutParams
        metaLp.bottomMargin = px(if (land) 12 else 70)
        metaView.layoutParams = metaLp
        val barView = findViewById<View>(R.id.bar)
        val barLp = barView.layoutParams as FrameLayout.LayoutParams
        barLp.bottomMargin = px(if (land) 10 else 58)
        barView.layoutParams = barLp
        railMore.translationY = 0f
    }

    fun isLandscape(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun initPlayer() {
        val http = OkHttpDataSource.Factory(api.media).setUserAgent("Reelix/1.0.0")
        val sources = DefaultDataSource.Factory(this, http)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(sources))
            .build()
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true
        )
        player.volume = if (muted) 0f else volumeValue
        player.setPlaybackSpeed(speed)
        player.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoLandscape = videoSize.width > videoSize.height
                    refreshRotate()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    fadePoster()
                    attachTo(index, 0)
                    if (pendingSeek > 0 && pendingPath == currentPath) {
                        val d = player.duration
                        if (d > 0 && pendingSeek >= d - 3000) {
                            player.seekTo(0)
                        } else {
                            var target = pendingSeek
                            if (d > 0) target = target.coerceAtMost((d - 2000).coerceAtLeast(0))
                            if (target > 500) player.seekTo(target)
                        }
                    }
                    pendingSeek = 0L
                    pendingPath = null
                    handler.removeCallbacks(audioCheck)
                    handler.postDelayed(audioCheck, 1800)
                }
                if (state == Player.STATE_ENDED) {
                    val dur = player.duration
                    val pos = player.currentPosition
                    if (singleLoop) {
                        player.seekTo(0)
                        player.play()
                    } else if (dur > 0 && pos < dur - 1500 && endRetry < 2) {
                        endRetry++
                        player.seekTo(0)
                        player.play()
                    } else {
                        endRetry = 0
                        autoAdvance()
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) reportProgress()
            }

            override fun onPlayerError(error: PlaybackException) {
                val cause = error.cause
                if (cause is HttpDataSource.InvalidResponseCodeException && cause.responseCode == 401) {
                    toast("登录已失效，请重新登录")
                    logout()
                    return
                }
                if (cause is HttpDataSource.InvalidResponseCodeException) {
                    val code = cause.responseCode
                    if (code == 404 || code == 403) {
                        toast("视频文件不可访问：" + code)
                    } else {
                        toast("读取视频失败：" + code)
                    }
                    return
                }
                videoLandscape = false
                refreshRotate()
                if (!transcodeTried) {
                    transcodeTried = true
                    tryTranscode()
                } else {
                    toast("该视频无法播放（" + error.errorCodeName + "）")
                }
            }
        })
    }

    private fun initPager() {
        adapter = PageAdapter(loader, { v -> api.thumbUrl(v) }) { pos, view ->
            if (pos == index) {
                attachPlayer(view)
                applyFit(view)
            }
        }
        pager.adapter = adapter
        pager.offscreenPageLimit = 1
        applySwipeMode(swipeMode)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (switchingDeck) return
                if (position != playedIndex) {
                    reportProgress()
                    index = position
                    saveIndex()
                    transcodeTried = false
                    play(position)
                }
            }
        })
    }

    private fun attachPlayer(view: PlayerView) {
        if (view.player !== player) view.player = player
    }

    private fun mimeOf(path: String): String {
        return when (path.substringAfterLast('.', "").lowercase()) {
            "mp4", "m4v", "f4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "flv" -> "video/x-flv"
            "ts", "m2ts", "mts" -> "video/mp2t"
            "wmv" -> "video/x-ms-wmv"
            "mpg", "mpeg", "vob" -> "video/mpeg"
            "3gp" -> "video/3gpp"
            "ogv" -> "video/ogg"
            "rmvb", "rm" -> "video/vnd.rn-realvideo"
            else -> ""
        }
    }

    private fun mediaItemFor(url: String, path: String): MediaItem {
        val builder = MediaItem.Builder().setUri(url)
        val mime = mimeOf(path)
        if (mime.isNotEmpty()) builder.setMimeType(mime)
        return builder.build()
    }

    private fun fmtTime(ms: Long): String {
        val t = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.getDefault(), "%d:%02d", t / 60, t % 60)
    }

    private fun checkAudio() {
        val v = deck.getOrNull(index) ?: return
        if (v.path != currentPath) return
        if (muted || transcodeTried) return
        if (player.playbackState != Player.STATE_READY) return
        if (player.duration <= 0) return
        if (player.audioFormat == null) {
            transcodeTried = true
            toast("音轨无法解码，正在转码…")
            tryTranscode()
        }
    }

    private fun applyFit(view: PlayerView) {
        view.resizeMode =
            if (fit == "cover") AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    fun applyFitToViews() {
        for (i in 0 until adapter.views.size()) applyFit(adapter.views.valueAt(i))
    }

    fun play(pos: Int) {
        val v = deck.getOrNull(pos) ?: return
        playedIndex = pos
        endRetry = 0
        videoLandscape = false
        refreshRotate()
        currentPath = v.path
        metaTitle.text = v.name
        metaDate.text = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(v.mtime))
        hintText.visibility = View.GONE
        for (i in 0 until adapter.views.size()) {
            if (adapter.views.keyAt(i) != pos) adapter.views.valueAt(i).player = null
        }
        attachTo(pos, 0)
        pendingSeek = if (v.pos > 2000) v.pos else 0L
        pendingPath = v.path
        handler.removeCallbacks(audioCheck)
        player.setMediaItem(mediaItemFor(api.streamUrl(v), v.path))
        player.prepare()
        player.playWhenReady = true
        player.setPlaybackSpeed(speed)
        player.volume = if (muted) 0f else volumeValue
        setBarWidth(0f)
        adapter.posterOf(pos)?.let {
            it.visibility = View.VISIBLE
            it.alpha = 1f
        }
        updateFavState(v)
    }

    private fun attachTo(pos: Int, attempt: Int) {
        if (pos != index) return
        val pv = adapter.views.get(pos)
        if (pv != null) {
            attachPlayer(pv)
            applyFit(pv)
            return
        }
        if (attempt < 20) {
            handler.postDelayed({ attachTo(pos, attempt + 1) }, 80)
        }
    }

    private fun autoAdvance() {
        val now = System.currentTimeMillis()
        if (now - lastEndAt < 2500) autoSkip++ else autoSkip = 0
        lastEndAt = now
        if (deck.isEmpty()) return
        if (index + 1 >= deck.size) {
            if (autoSkip > 3) {
                autoSkip = 0
                toast("连续播放异常，已暂停自动切换")
                return
            }
            autoSkip = 0
            index = 0
            saveIndex()
            if (pager.currentItem != 0) pager.setCurrentItem(0, false)
            play(0)
            return
        }
        if (autoSkip > 3) {
            autoSkip = 0
            toast("连续播放异常，已暂停自动切换")
            return
        }
        nextPage()
    }

    private fun saveIndex() {
        if (tab == "fav") favIndex = index else homeIndex = index
    }

    private fun setBarWidth(ratio: Float) {
        val lp = barFill.layoutParams as FrameLayout.LayoutParams
        lp.width = (bar.width * ratio).toInt()
        barFill.layoutParams = lp
    }

    private fun fadePoster() {
        val poster = adapter.posterOf(index) ?: return
        if (poster.alpha == 0f) return
        poster.animate().alpha(0f).setDuration(240).withEndAction {
            poster.visibility = View.GONE
        }.start()
    }

    private fun nextPage() {
        if (switchingDeck) return
        val cur = maxOf(index, pager.currentItem)
        if (cur + 1 < deck.size) {
            index = cur + 1
            saveIndex()
            pager.setCurrentItem(cur + 1, true)
        }
    }

    private fun prevPage() {
        if (switchingDeck) return
        val cur = minOf(index, pager.currentItem)
        if (cur - 1 >= 0) {
            index = cur - 1
            saveIndex()
            pager.setCurrentItem(cur - 1, true)
        }
    }

    fun updateFavState(v: Video) {
        val on = favCache.contains(v.path) || v.fav
        favIcon.setColorFilter(if (on) Color.parseColor("#FFFF2D55") else Color.WHITE)
        favLabel.text = if (on) "已收藏" else "收藏"
        favLabel.setTextColor(if (on) Color.parseColor("#FFFFD5DE") else Color.parseColor("#EBFFFFFF"))
    }

    private fun loadAll() {
        busy = true
        val seq = ++loadSeq
        CoroutineScope(Dispatchers.IO).launch {
            var err: String? = null
            var settings: JSONObject? = null
            var list: List<Video> = emptyList()
            var favs: List<Video> = emptyList()
            var folders: List<Pair<String, Int>> = emptyList()
            try {
                settings = api.settings()
                list = api.deck(prefs.folder, "", System.currentTimeMillis().toString())
                favs = api.favList()
                val fa = api.folders()
                val tmp = ArrayList<Pair<String, Int>>()
                for (i in 0 until fa.length()) {
                    val o = fa.optJSONObject(i) ?: continue
                    tmp.add(o.optString("name") to o.optInt("count"))
                }
                folders = tmp
            } catch (e: Exception) {
                err = e.message ?: "网络错误"
            }
            withContext(Dispatchers.Main) {
                if (seq != loadSeq) return@withContext
                busy = false
                if (err != null) {
                    if (err.contains("401")) {
                        toast("登录已失效，请重新登录")
                        logout()
                    } else {
                        toast("加载失败：$err")
                    }
                    return@withContext
                }
                folderNames = folders
                favCache.clear()
                favs.forEach { if (it.fav) favCache.add(it.path) }
                if (favDeck.isEmpty()) favDeck = favs.toMutableList()
                settings?.let { applyServerSettings(it) }
                homeDeck = list.toMutableList()
                if (tab == "home") {
                    if (homeDeck.isEmpty()) {
                        deck = mutableListOf()
                        adapter.items = deck
                        index = 0
                        homeIndex = 0
                        metaTitle.text = "没有视频"
                        metaDate.text = ""
                        toast("媒体目录里还没有视频")
                    } else {
                        switchDeck(homeDeck, homeIndex)
                    }
                }
                updateRailState()
            }
        }
    }

    private fun applyServerSettings(s: JSONObject) {
        val th = s.optString("theme", "")
        if ((th == "dark" || th == "light") && th != theme) {
            theme = th
            prefs.theme = th
            applyThemeChrome()
        }
        applySwipeMode(s.optString("swipe_mode", swipeMode))
        val f = s.optString("fit", "")
        if (f == "contain" || f == "cover") {
            fit = f
            prefs.fit = f
            applyFitToViews()
        }
        val sp = s.optString("speed", "")
        val spf = sp.toFloatOrNull()
        if (spf != null && spf > 0f) {
            speed = spf
            prefs.speed = spf
            player.setPlaybackSpeed(spf)
        }
        startMute = flag(s, "start_mute", prefs.startMute)
        prefs.startMute = startMute
        muted = startMute
        player.volume = if (muted) 0f else volumeValue
        singleLoop = flag(s, "loop_single", singleLoop)
        prefs.loopSingle = singleLoop
        autoTranscode = flag(s, "transcode_auto", autoTranscode)
        prefs.autoTranscode = autoTranscode
        val vol = s.optString("volume", "").toFloatOrNull()
        if (vol != null) {
            volumeValue = vol.coerceIn(0f, 1f)
            player.volume = if (muted) 0f else volumeValue
        }
        val fd = s.optString("folder", "")
        if (fd.isNotEmpty()) prefs.folder = fd
        updateRailState()
    }

    private fun flag(s: JSONObject, key: String, def: Boolean): Boolean {
        if (!s.has(key)) return def
        val v = s.optString(key, "")
        return v == "1" || v == "true" || v == "True"
    }

    fun applySwipeMode(v: String) {
        swipeMode = "vertical"
        pager.isUserInputEnabled = false
        pager.orientation = ViewPager2.ORIENTATION_VERTICAL
    }

    fun reloadDeck() {
        val targetTab = tab
        val seq = ++loadSeq
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val list = if (targetTab == "fav") {
                    api.favList("", "random")
                } else {
                    api.deck(prefs.folder, "", System.currentTimeMillis().toString())
                }
                withContext(Dispatchers.Main) {
                    if (seq != loadSeq) return@withContext
                    if (list.isEmpty()) {
                        toast("没有可播放的视频")
                        return@withContext
                    }
                    val rotated = ArrayList(list)
                    rotated.shuffle()
                    if (deck.size == rotated.size && deck.map { it.path } == rotated.map { it.path }) {
                        rotated.add(rotated.removeAt(0))
                    }
                    if (targetTab == "fav") {
                        favDeck = rotated.toMutableList()
                        favIndex = 0
                    } else {
                        homeDeck = rotated.toMutableList()
                        homeIndex = 0
                    }
                    if (tab != targetTab) return@withContext
                    transcodeTried = false
                    switchDeck(rotated, 0)
                    autoSkip = 0
                    toast("已换一批")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("刷新失败：${e.message}") }
            }
        }
    }

    private fun initRail() {
        findViewById<View>(R.id.btnSearch).setOnClickListener { openSearch() }
        findViewById<View>(R.id.btnFav).setOnClickListener { toggleFav() }
        findViewById<View>(R.id.btnRefresh).setOnClickListener { if (tab != "mine") reloadDeck() }
        findViewById<View>(R.id.btnMute).setOnClickListener { toggleMute() }
        btnMore.setOnClickListener { toggleMore() }
        findViewById<View>(R.id.btnShare).setOnClickListener { shareCurrent() }
        findViewById<View>(R.id.btnSpeed).setOnClickListener { cycleSpeed() }
        findViewById<View>(R.id.btnFit).setOnClickListener { toggleFit() }
        btnRotate.setOnClickListener { toggleOrientation() }
        bar.setOnTouchListener { v, e ->
            val ratio = (e.x / v.width.toFloat()).coerceIn(0f, 1f)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    setBarWidth(ratio)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    setBarWidth(ratio)
                    val dur = player.duration
                    if (dur > 0) player.seekTo((dur * ratio).toLong())
                    true
                }
                MotionEvent.ACTION_UP -> {
                    setBarWidth(ratio)
                    val dur = player.duration
                    if (dur > 0) player.seekTo((dur * ratio).toLong())
                    true
                }
                else -> false
            }
        }
    }

    fun toggleMore() {
        val open = railMore.visibility != View.VISIBLE
        railMore.visibility = if (open) View.VISIBLE else View.GONE
        val others = listOf(R.id.btnSearch, R.id.btnFav, R.id.btnRefresh, R.id.btnMute, R.id.btnRotate)
        others.forEach { findViewById<View>(it).visibility = if (open) View.GONE else View.VISIBLE }
        if (open) {
            railMore.translationY = 0f
        } else {
            railMore.translationY = 0f
            refreshRotate()
        }
    }

    fun toggleMute() {
        muted = !muted
        if (!muted && volumeValue < 0.1f) {
            volumeValue = 1f
            prefs.volume = 1f
        }
        player.volume = if (muted) 0f else volumeValue
        updateRailState()
        toast(if (muted) "已静音" else "已取消静音")
    }

    fun updateRailState() {
        muteIcon.setImageResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume)
        muteLabel.text = if (muted) "静音" else "有声"
        muteIcon.alpha = if (muted) 0.62f else 1f
        speedLabel.text = fmtSpeed(speed)
        fitLabel.text = if (fit == "cover") "铺满" else "适应"
    }

    fun fmtSpeed(v: Float): String =
        if (v == v.toInt().toFloat()) "${v.toInt()}x" else "${v}x"

    fun cycleSpeed() {
        val list = listOf(1f, 1.25f, 1.5f, 2f, 0.5f)
        val i = list.indexOfFirst { it == speed }
        speed = list[(i + 1) % list.size]
        prefs.speed = speed
        player.setPlaybackSpeed(speed)
        updateRailState()
        toast("倍速 ${fmtSpeed(speed)}")
        syncSetting("speed", speed.toString())
    }

    fun toggleFit() {
        fit = if (fit == "cover") "contain" else "cover"
        prefs.fit = fit
        applyFitToViews()
        updateRailState()
        toast(if (fit == "cover") "铺满画面" else "适应全片")
        syncSetting("fit", fit)
    }

    private fun toggleOrientation() {
        if (isLandscape()) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        handler.postDelayed({ applyChromeMargins(); refreshRotate() }, 320)
    }

    fun toggleFav() {
        val v = deck.getOrNull(index) ?: return
        val on = !(favCache.contains(v.path) || v.fav)
        favIcon.animate().scaleX(1.28f).scaleY(1.28f).setDuration(110).withEndAction {
            favIcon.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
        }.start()
        if (on) favCache.add(v.path) else favCache.remove(v.path)
        deck[index] = v.copy(fav = on)
        for (i in homeDeck.indices) if (homeDeck[i].path == v.path) homeDeck[i] = homeDeck[i].copy(fav = on)
        for (i in favDeck.indices) if (favDeck[i].path == v.path) favDeck[i] = favDeck[i].copy(fav = on)
        updateFavState(deck[index])
        toast(if (on) "已收藏" else "已取消收藏")
        CoroutineScope(Dispatchers.IO).launch {
            try {
                api.setFav(v.path, on)
            } catch (_: Exception) {
            }
        }
        if (!on && tab == "fav") {
            switchingDeck = true
            favDeck.removeAll { it.path == v.path }
            if (favDeck.isEmpty()) {
                if (pager.currentItem != 0) pager.setCurrentItem(0, false)
                deck = mutableListOf()
                adapter.items = deck
                playedIndex = -1
                index = 0
                favIndex = 0
                metaTitle.text = "还没有收藏"
                metaDate.text = ""
                player.stop()
                handler.postDelayed({ switchingDeck = false }, 120)
            } else {
                val np = index.coerceIn(0, favDeck.size - 1)
                switchDeck(favDeck, np)
            }
        }
    }

    private fun shareCurrent() {
        val v = deck.getOrNull(index) ?: return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val link = api.share(v.path)
                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${v.name}\n$link")
                    }
                    startActivity(Intent.createChooser(intent, "分享视频"))
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("分享失败：${e.message}") }
            }
        }
    }

    private fun tryTranscode() {
        val v = deck.getOrNull(index) ?: return
        toast("正在转码，请稍候…")
        CoroutineScope(Dispatchers.IO).launch {
            try {
                api.prepare(v.path)
                var ok = false
                for (i in 0 until 240) {
                    if (api.transcodedReady(v)) {
                        ok = true
                        break
                    }
                    delay(1000)
                }
                withContext(Dispatchers.Main) {
                    if (ok) {
                        if (deck.getOrNull(index)?.path != v.path) return@withContext
                        player.setMediaItem(
                            MediaItem.Builder()
                                .setUri(api.transcodedUrl(v))
                                .setMimeType("video/mp4")
                                .build()
                        )
                        player.prepare()
                        player.playWhenReady = true
                        player.play()
                    } else {
                        toast("转码超时，该视频暂时无法播放")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("转码失败：${e.message}") }
            }
        }
    }

    private fun initTabs() {
        findViewById<View>(R.id.tabHome).setOnClickListener { onTab("home") }
        findViewById<View>(R.id.tabFav).setOnClickListener { onTab("fav") }
        findViewById<View>(R.id.tabMine).setOnClickListener { onTab("mine") }
    }

    fun onTab(target: String) {
        if (target == "mine") {
            if (tab == "mine" && minePanel.visibility == View.VISIBLE) return
            saveIndex()
            hidePanels()
            stage.visibility = View.GONE
            tab = "mine"
            viewMode = "feed"
            player.pause()
            buildMine()
            minePanel.visibility = View.VISIBLE
            updateTabs()
            return
        }
        if (tab == target && minePanel.visibility != View.VISIBLE) {
            viewMode = if (viewMode == "feed") "grid" else "feed"
            if (viewMode == "grid") {
                showGrid()
            } else {
                hidePanels()
                stage.visibility = View.VISIBLE
                applyTabDeck()
            }
            updateTabs()
            return
        }
        saveIndex()
        tab = target
        viewMode = "feed"
        autoSkip = 0
        hidePanels()
        stage.visibility = View.VISIBLE
        applyTabDeck()
        if (target == "fav") refreshFavCache()
        updateTabs()
    }

    private fun applyTabDeck() {
        val list = if (tab == "fav") favDeck else homeDeck
        if (list.isEmpty()) {
            if (tab == "fav") loadFavFeed() else loadAll()
            return
        }
        switchDeck(list, if (tab == "fav") favIndex else homeIndex)
    }

    private fun switchDeck(list: List<Video>, pos: Int) {
        val changed = deck.map { it.path } != list.map { it.path }
        if (changed) {
            switchingDeck = true
            player.stop()
            if (pager.currentItem != 0) pager.setCurrentItem(0, false)
            deck = list.toMutableList()
            adapter.items = deck
        }
        if (deck.isEmpty()) {
            switchingDeck = false
            return
        }
        val p = pos.coerceIn(0, deck.size - 1)
        index = p
        saveIndex()
        pager.post {
            if (deck.size <= p) {
                switchingDeck = false
                return@post
            }
            if (pager.currentItem != p) pager.setCurrentItem(p, false)
            index = p
            saveIndex()
            play(p)
            handler.postDelayed({ switchingDeck = false }, 120)
        }
    }

    fun hidePanels() {
        gridPanel.visibility = View.GONE
        searchPanel.visibility = View.GONE
        minePanel.visibility = View.GONE
        stage.visibility = View.VISIBLE
    }

    private fun loadFavFeed() {
        stage.visibility = View.VISIBLE
        val seq = ++loadSeq
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val list = api.favList()
                withContext(Dispatchers.Main) {
                    if (seq != loadSeq) return@withContext
                    favDeck = list.toMutableList()
                    favCache.clear()
                    favDeck.forEach { favCache.add(it.path) }
                    if (tab != "fav") return@withContext
                    if (favDeck.isEmpty()) {
                        switchingDeck = true
                        if (pager.currentItem != 0) pager.setCurrentItem(0, false)
                        deck = mutableListOf()
                        adapter.items = deck
                        playedIndex = -1
                        index = 0
                        favIndex = 0
                        metaTitle.text = "还没有收藏"
                        metaDate.text = ""
                        player.stop()
                        toast("还没有收藏")
                        handler.postDelayed({ switchingDeck = false }, 120)
                        return@withContext
                    }
                    switchDeck(favDeck, favIndex)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("加载收藏失败：${e.message}") }
            }
        }
    }

    private fun refreshFavCache() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val list = api.favList()
                withContext(Dispatchers.Main) {
                    if (tab != "fav") {
                        favDeck = list.toMutableList()
                        return@withContext
                    }
                    favCache.clear()
                    list.forEach { favCache.add(it.path) }
                    favDeck = list.toMutableList()
                    val cur = deck.getOrNull(index)?.path
                    val np = favDeck.indexOfFirst { it.path == cur }
                    if (np >= 0) {
                        deck[index] = favDeck[np]
                        updateFavState(deck[index])
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun updateTabs() {
        val onColor = if (theme == "light") Color.parseColor("#FF141518") else Color.WHITE
        val offColor = if (theme == "light") Color.parseColor("#8C141518") else Color.parseColor("#8CFFFFFF")
        val items = listOf(
            Triple(R.id.tabHomeIcon, R.id.tabHomeText, "home"),
            Triple(R.id.tabFavIcon, R.id.tabFavText, "fav"),
            Triple(R.id.tabMineIcon, R.id.tabMineText, "mine")
        )
        items.forEach { (iconId, textId, name) ->
            val active = tab == name
            val icon = findViewById<ImageView>(iconId)
            val txt = findViewById<TextView>(textId)
            icon.alpha = if (active) 1f else 0.55f
            icon.setColorFilter(if (active) onColor else offColor)
            txt.setTextColor(if (active) onColor else offColor)
        }
    }

    private fun initGrid() {
        cardAdapter = CardAdapter(loader, { v -> api.thumbUrl(v) }) { pos, _ ->
            val list = gridItems.toMutableList()
            if (list.isEmpty() || pos !in list.indices) return@CardAdapter
            viewMode = "feed"
            hidePanels()
            switchDeck(list, pos)
            updateTabs()
        }
        gridView.layoutManager = GridLayoutManager(this, 3)
        gridView.adapter = cardAdapter
        gridView.setHasFixedSize(false)
        gridView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dy <= 0) return
                val lm = rv.layoutManager as? GridLayoutManager ?: return
                if (lm.findLastVisibleItemPosition() >= rv.adapter!!.itemCount - 9) loadMoreGrid()
            }
        })
        findViewById<View>(R.id.gridRefresh).setOnClickListener { showGrid(true) }
    }

    fun showGrid(force: Boolean = false) {
        val isFav = tab == "fav"
        gridPanel.visibility = View.VISIBLE
        stage.visibility = View.GONE
        gridTitle.text = if (isFav) "收藏" else "推荐"
        if (!force && gridTab == tab && gridItems.isNotEmpty()) return
        val pre = if (isFav) favDeck else homeDeck
        gridTotal = 0
        gridOffset = 0
        gridMore = false
        gridLoading = false
        gridSeed = System.currentTimeMillis().toString()
        if (pre.isNotEmpty()) {
            gridItems = pre.take(GRID_PAGE).toMutableList()
            gridTab = tab
            cardAdapter?.items = gridItems
        }
        val seq = ++gridSeq
        gridCount.text = if (gridItems.isEmpty()) "加载中…" else "${gridItems.size} 条 · 加载中…"
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (isFav) {
                    val list = api.favList("", "random")
                    withContext(Dispatchers.Main) {
                        if (seq != gridSeq) return@withContext
                        gridItems = list.toMutableList()
                        gridTotal = list.size
                        gridOffset = list.size
                        gridMore = false
                        gridTab = tab
                        cardAdapter?.items = gridItems
                        gridCount.text = "${gridItems.size} 条"
                        gridItems.forEach { if (it.fav) favCache.add(it.path) }
                        if (force) toast("收藏已刷新")
                    }
                } else {
                    val page = api.videosPage(prefs.folder, "", "random", gridSeed, GRID_PAGE, 0)
                    withContext(Dispatchers.Main) {
                        if (seq != gridSeq) return@withContext
                        gridItems = page.items.toMutableList()
                        gridTotal = page.total
                        gridOffset = page.next
                        gridMore = page.items.size >= GRID_PAGE && gridOffset < gridTotal
                        gridTab = tab
                        cardAdapter?.items = gridItems
                        updateGridCount()
                        gridItems.forEach { if (it.fav) favCache.add(it.path) }
                        if (force) toast("已刷新")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (seq != gridSeq) return@withContext
                    updateGridCount()
                    toast("加载失败：${e.message}")
                }
            }
        }
    }

    fun updateGridCount() {
        gridCount.text = if (gridTotal > gridItems.size) "已加载 ${gridItems.size} / 共 $gridTotal 条"
        else "${gridItems.size} 条"
    }

    fun loadMoreGrid() {
        if (tab != "home" || viewMode != "grid" || gridPanel.visibility != View.VISIBLE) return
        if (gridLoading || !gridMore || gridOffset >= gridTotal) return
        gridLoading = true
        val seq = gridSeq
        val seed = gridSeed
        val off = gridOffset
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val page = api.videosPage(prefs.folder, "", "random", seed, GRID_PAGE, off)
                withContext(Dispatchers.Main) {
                    if (seq != gridSeq) {
                        gridLoading = false
                        return@withContext
                    }
                    if (page.items.isNotEmpty()) {
                        val seen = gridItems.map { it.path }.toHashSet()
                        val add = page.items.filter { seen.add(it.path) }
                        if (add.isNotEmpty()) {
                            gridItems = (gridItems + add).toMutableList()
                            cardAdapter?.items = gridItems
                        }
                        page.items.forEach { if (it.fav) favCache.add(it.path) }
                    }
                    gridTotal = page.total
                    gridOffset = page.next
                    gridMore = page.items.isNotEmpty() && gridOffset < gridTotal
                    gridLoading = false
                    updateGridCount()
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) { gridLoading = false }
            }
        }
    }

    private fun initSearch() {
        searchAdapter = CardAdapter(loader, { v -> api.thumbUrl(v) }) { pos, _ ->
            if (pos !in searchItems.indices) return@CardAdapter
            viewMode = "feed"
            hidePanels()
            switchDeck(searchItems.toMutableList(), pos)
        }
        searchView.layoutManager = GridLayoutManager(this, 3)
        searchView.adapter = searchAdapter
        findViewById<View>(R.id.searchCancel).setOnClickListener {
            searchPanel.visibility = View.GONE
            stage.visibility = View.VISIBLE
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(searchInput.windowToken, 0)
            if (deck.isNotEmpty()) player.play()
        }
        var task: Runnable? = null
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                task?.let { handler.removeCallbacks(it) }
                val q = s?.toString() ?: ""
                task = Runnable { doSearch(q) }
                handler.postDelayed(task!!, 320)
            }
        })
    }

    private fun doSearch(q: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val list = api.videos(prefs.folder, q, "name", 150)
                withContext(Dispatchers.Main) {
                    searchItems = list
                    searchAdapter?.items = list
                    searchEmpty.visibility = if (list.isEmpty() && q.isNotBlank()) View.VISIBLE else View.GONE
                }
            } catch (_: Exception) {
            }
        }
    }

    fun openSearch() {
        searchPanel.visibility = View.VISIBLE
        stage.visibility = View.GONE
        searchInput.setText("")
        searchItems = emptyList()
        searchAdapter?.items = emptyList()
        searchEmpty.visibility = View.GONE
        searchInput.requestFocus()
        searchInput.postDelayed({
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
        }, 150)
    }

    private fun initGesture() {
        gesture = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!isStageTap(e)) return false
                togglePlay()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!isStageTap(e)) return false
                toggleFav()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (!isStageTap(e)) return
                longPressed = true
                speedBeforeHold = player.playbackParameters.speed
                player.setPlaybackSpeed(2f)
                showGTip("2x 快进中")
            }
        })
        handler.postDelayed({
            if (hintText.alpha > 0f) hintText.animate().alpha(0f).setDuration(700).start()
        }, 6000)
    }

    private fun isStageTap(e: MotionEvent): Boolean {
        if (stage.visibility != View.VISIBLE) return false
        if (!isLandscape() && e.rawY > resources.displayMetrics.heightPixels - px(62)) return false
        if (gridPanel.visibility == View.VISIBLE) return false
        if (minePanel.visibility == View.VISIBLE) return false
        if (searchPanel.visibility == View.VISIBLE) return false
        if (startInRail) return false
        if (startInBar) return false
        return true
    }

    private fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
            showPulse(R.drawable.ic_play)
            reportProgress()
        } else {
            player.play()
            showPulse(R.drawable.ic_pause)
        }
    }

    private fun showPulse(icon: Int) {
        pulse.setImageResource(icon)
        pulse.alpha = 0f
        pulse.animate().alpha(1f).setDuration(110).start()
        handler.postDelayed({ pulse.animate().alpha(0f).setDuration(220).start() }, 500)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                lastY = ev.rawY
                dragDx = 0f
                dragDy = 0f
                adjusting = false
                swiping = false
                swipeLock = false
                longPressed = false
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(ev) }
                if (railMore.visibility == View.VISIBLE &&
                    ev.rawX < w - px(74)) {
                    toggleMore()
                    return true
                }
                edgeMode = when {
                    ev.rawY < h / 3f && ev.rawX < w / 3f -> 1
                    ev.rawY < h / 3f && ev.rawX > w * 2f / 3f -> 2
                    else -> 0
                }
                val loc = IntArray(2)
                rail.getLocationOnScreen(loc)
                startInRail = ev.rawX >= loc[0] - px(8) && ev.rawY >= loc[1] - px(8) && ev.rawX <= loc[0] + rail.width + px(8)
                val bl = IntArray(2)
                bar.getLocationOnScreen(bl)
                startInBar = ev.rawY >= bl[1] - px(34) && ev.rawY < bl[1] - px(4)
                seekDragging = false
                seekTargetRatio = 0f
                gesture?.onTouchEvent(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                gesture?.onTouchEvent(ev)
                velocity?.addMovement(ev)
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                dragDx = dx
                dragDy = dy
                val ax = abs(dx)
                val ay = abs(dy)
                if (longPressed && Math.hypot(dx.toDouble(), dy.toDouble()) > px(10)) {
                    player.setPlaybackSpeed(speedBeforeHold)
                    longPressed = false
                }
                if (!seekDragging && !adjusting && !swipeLock && !startInRail && ax > px(12) && ax > ay * 1.3f) {
                    seekDragging = true
                    val dur = player.duration
                    seekStartRatio = if (dur > 0) {
                        player.currentPosition.toFloat() / dur
                    } else {
                        0f
                    }
                    seekTargetRatio = seekStartRatio
                }
                if (seekDragging) {
                    val dur = player.duration
                    if (dur > 0) {
                        seekTargetRatio = (seekStartRatio + dx / w).coerceIn(0f, 1f)
                        setBarWidth(seekTargetRatio)
                        showGTip(fmtTime((dur * seekTargetRatio).toLong()) + " / " + fmtTime(dur))
                    }
                    return super.dispatchTouchEvent(ev)
                }
                if (adjusting) {
                    val ratio = -dy / h
                    if (edgeMode == 1) {
                        brightValue = (brightValue + ratio * 1.7f).coerceIn(0.02f, 1f)
                        setBrightness(brightValue)
                        showGTip("亮度 " + (brightValue * 100).toInt() + "%")
                    } else if (edgeMode == 2) {
                        volumeValue = (volumeValue + ratio * 1.9f).coerceIn(0f, 1f)
                        prefs.volume = volumeValue
                        player.volume = if (muted) 0f else volumeValue
                        if (muted && volumeValue > 0.05f) {
                            muted = false
                            updateRailState()
                        }
                        showGTip("音量 " + (volumeValue * 100).toInt() + "%")
                    }
                    return super.dispatchTouchEvent(ev)
                }
                if (swipeLock || !isStageTap(ev)) return super.dispatchTouchEvent(ev)
                if (edgeMode != 0 && !swipeLock && ay > px(24) && ay > ax * 1.8f) {
                    adjusting = true
                    pager.requestDisallowInterceptTouchEvent(true)
                    return super.dispatchTouchEvent(ev)
                }
                if (ay > ax * 1.2f) {
                    if (ay > h * 0.06f) {
                        if (dy < 0) nextPage() else prevPage()
                        swipeLock = true
                        swiping = false
                    } else if (ay > px(10)) {
                        swiping = true
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                gesture?.onTouchEvent(ev)
                velocity?.addMovement(ev)
                if (seekDragging) {
                    val dur = player.duration
                    if (dur > 0) {
                        player.seekTo((dur * seekTargetRatio).toLong())
                        setBarWidth(seekTargetRatio)
                    }
                    seekDragging = false
                    adjusting = false
                    swiping = false
                    swipeLock = false
                    edgeMode = 0
                    velocity?.recycle()
                    velocity = null
                    pager.requestDisallowInterceptTouchEvent(false)
                    return super.dispatchTouchEvent(ev)
                }
                if (!swipeLock && !adjusting && isStageTap(ev)) {
                    velocity?.computeCurrentVelocity(1000)
                    val vx = velocity?.xVelocity ?: 0f
                    val vy = velocity?.yVelocity ?: 0f
                    val ax = abs(dragDx)
                    val ay = abs(dragDy)
                    if (abs(vy) > 750f && ay >= ax * 0.7f) {
                        if (vy < 0) nextPage() else prevPage()
                        swipeLock = true
                    } else if (ay > h * 0.10f && ay > ax) {
                        if (dragDy < 0) nextPage() else prevPage()
                        swipeLock = true
                    }
                }
                if (longPressed) {
                    player.setPlaybackSpeed(speedBeforeHold)
                    longPressed = false
                }
                if (adjusting && edgeMode == 2) syncSetting("volume", volumeValue.toString())
                adjusting = false
                swiping = false
                swipeLock = false
                edgeMode = 0
                velocity?.recycle()
                velocity = null
                pager.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun showGTip(s: String) {
        gtip.text = s
        gtip.animate().cancel()
        gtip.alpha = 1f
        gtipTask?.let { handler.removeCallbacks(it) }
        gtipTask = Runnable { gtip.animate().alpha(0f).setDuration(280).start() }
        handler.postDelayed(gtipTask!!, 900)
    }

    private fun readBrightness(): Float {
        val v = window.attributes.screenBrightness
        return if (v < 0f) 0.5f else v
    }

    private fun setBrightness(v: Float) {
        val lp = window.attributes
        lp.screenBrightness = v
        window.attributes = lp
    }

    private fun startTicker() {
        val ticker = object : Runnable {
            override fun run() {
                if (currentPath != null) {
                    val dur = player.duration
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    if (dur > 0) setBarWidth((pos.toFloat() / dur).coerceIn(0f, 1f))
                    val now = System.currentTimeMillis()
                    if (player.isPlaying && now - lastReport > 10000) {
                        lastReport = now
                        reportProgress()
                    }
                }
                handler.postDelayed(this, 500)
            }
        }
        handler.post(ticker)
    }

    fun reportProgress() {
        val v = deck.getOrNull(index) ?: return
        if (currentPath != v.path) return
        val pos = player.currentPosition
        val dur = player.duration
        if (dur <= 0 || pos <= 0) return
        val playing = player.isPlaying
        val keep = if (pos >= dur - 2500 || pos >= dur * 0.98) 0L else pos
        CoroutineScope(Dispatchers.IO).launch {
            try {
                api.progress(v.path, keep, dur, playing)
            } catch (_: Exception) {
            }
        }
    }

    fun syncSetting(key: String, value: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                api.saveSettings(mapOf(key to value))
            } catch (_: Exception) {
            }
        }
    }

    fun toast(msg: String) {
        toastView.text = msg
        toastView.visibility = View.VISIBLE
        toastView.animate().cancel()
        toastView.alpha = 1f
        toastTask?.let { handler.removeCallbacks(it) }
        toastTask = Runnable {
            toastView.animate().alpha(0f).setDuration(240).withEndAction {
                toastView.visibility = View.GONE
            }.start()
        }
        handler.postDelayed(toastTask!!, 1700)
    }

    fun logout() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                api.logout()
            } catch (_: Exception) {
            }
            prefs.clearSession()
            withContext(Dispatchers.Main) {
                startActivity(Intent(this@MainActivity, LoginActivity::class.java))
                finish()
            }
        }
    }

    fun applyThemeChrome() {
        val light = theme == "light"
        val panel = if (light) Color.parseColor("#FFF4F5F7") else Color.parseColor("#FF0B0B0D")
        val text = if (light) Color.parseColor("#FF141518") else Color.WHITE
        val dim = if (light) Color.parseColor("#FF7A8089") else Color.parseColor("#FF989EA6")
        gridPanel.setBackgroundColor(panel)
        searchPanel.setBackgroundColor(panel)
        minePanel.setBackgroundColor(panel)
        tabbar.setBackgroundResource(if (light) R.drawable.bg_tabbar_light else R.drawable.bg_tabbar)
        gridTitle.setTextColor(text)
        gridCount.setTextColor(dim)
        searchEmpty.setTextColor(dim)
        searchInput.setTextColor(text)
        searchInput.setBackgroundResource(if (light) R.drawable.bg_input_light else R.drawable.bg_input)
        prefs.theme = theme
        updateTabs()
        val chipText = (findViewById<View>(R.id.gridRefresh) as? android.view.ViewGroup)?.getChildAt(1)
        (chipText as? TextView)?.setTextColor(text)
        if (minePanel.visibility == View.VISIBLE) buildMine()
    }

    override fun onPause() {
        super.onPause()
        if (stage.visibility == View.VISIBLE) player.pause()
        reportProgress()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player.release()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyChromeMargins()
        refreshRotate()
    }
}
