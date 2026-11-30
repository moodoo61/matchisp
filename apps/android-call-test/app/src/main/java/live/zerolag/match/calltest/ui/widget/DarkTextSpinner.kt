package live.zerolag.match.calltest.ui.widget

import android.content.Context
import android.widget.ArrayAdapter
import live.zerolag.match.calltest.R

fun spinnerAdapter(context: Context, items: List<String>): ArrayAdapter<String> {
    return ArrayAdapter(context, R.layout.item_spinner, items).apply {
        setDropDownViewResource(R.layout.item_spinner)
    }
}
