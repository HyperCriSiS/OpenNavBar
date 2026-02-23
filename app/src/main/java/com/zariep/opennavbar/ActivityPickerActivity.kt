package com.zariep.opennavbar

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class ActivityPickerActivity : AppCompatActivity() {
	private lateinit var recyclerView: RecyclerView
	private lateinit var searchBar: EditText
	private lateinit var adapter: ActivityAdapter
	private val allActivities = mutableListOf<ActivityItem>()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_picker)

		searchBar = findViewById(R.id.searchBar)
		recyclerView = findViewById(R.id.recyclerView)
		recyclerView.layoutManager = LinearLayoutManager(this)

		loadActivities()

		searchBar.addTextChangedListener(object : TextWatcher {
			override fun afterTextChanged(s: Editable?) {
				filter(s.toString())
			}
			override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
			override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
		})
	}

	private fun loadActivities() {
		val pkgManager = packageManager
		allActivities.clear()

		val packages = pkgManager.getInstalledPackages(PackageManager.GET_ACTIVITIES)

		for (pkg in packages) {
			val activities = pkg.activities ?: continue
			for (activityInfo in activities) {
				allActivities.add(
					ActivityItem(
						name = activityInfo.loadLabel(pkgManager).toString()
							.ifBlank { activityInfo.name },
						componentName = "${activityInfo.packageName}/${activityInfo.name}",
						icon = runCatching { activityInfo.loadIcon(pkgManager) }
							.getOrElse { pkgManager.defaultActivityIcon },
						isExported = activityInfo.exported
					)
				)
			}
		}

		allActivities.sortBy { it.name }

		adapter = ActivityAdapter(allActivities) { selected ->
			returnResult(selected.componentName)
		}
		recyclerView.adapter = adapter
	}

	private fun filter(text: String) {
		val filteredList = if (text.isEmpty()) {
			allActivities.toList()
		} else {
			allActivities.filter {
				it.name.contains(text, ignoreCase = true) ||
				it.componentName.contains(text, ignoreCase = true)
			}
		}
		adapter.updateList(filteredList)

		findViewById<Button>(R.id.btnManualEntry).apply {
			visibility = if (text.isNotEmpty()) View.VISIBLE else View.GONE
			this.text = getString(R.string.label_use_manual, text)
			setOnClickListener { returnResult(text) }
		}
	}

	private fun returnResult(component: String) {
		val data = Intent()
		data.putExtra("selected_component", component)
		setResult(RESULT_OK, data)
		finish()
	}

	data class ActivityItem(
		val name: String,
		val componentName: String,
		val icon: android.graphics.drawable.Drawable,
		val isExported: Boolean
	)

	class ActivityAdapter(
		private var list: List<ActivityItem>,
		val onClick: (ActivityItem) -> Unit
	) : RecyclerView.Adapter<ActivityAdapter.ViewHolder>() {

		fun updateList(newList: List<ActivityItem>) {
			list = newList
			notifyDataSetChanged()
		}

		override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
			ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_activity, parent, false))

		override fun onBindViewHolder(holder: ViewHolder, position: Int) {
			val item = list[position]
			val context = holder.itemView.context
			holder.title.text = item.name
			holder.sub.text = buildString {
				append(item.componentName)
				if (!item.isExported) append(" ${context.getString(R.string.label_hidden)}")
			}
			holder.icon.setImageDrawable(item.icon)
			holder.itemView.setOnClickListener { onClick(item) }
		}

		override fun getItemCount() = list.size

		class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
			val title = v.findViewById<TextView>(R.id.textName)
			val sub = v.findViewById<TextView>(R.id.textComponent)
			val icon = v.findViewById<ImageView>(R.id.imgIcon)
		}
	}
}