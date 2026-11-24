package app.orchard.tv.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.datitv.app.QuizBridge

/**
 * datitv 答对一题后回传的加时。加时留在 datitv 自己的 deadline 上，这里只留一条日志：
 * 桌面自带的儿童/长辈模式与答题解锁各归各的，答题不再动桌面那套额度。
 */
class QuizRewardReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != QuizBridge.ACTION_REWARDED) return
        val minutes = intent.getIntExtra(QuizBridge.EXTRA_MINUTES, 0)
        if (minutes <= 0) return
        DiagLog.i("quiz: answered right, $minutes more minutes")
    }
}
