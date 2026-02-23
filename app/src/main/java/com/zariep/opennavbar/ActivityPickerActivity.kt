package com.zariep.opennavbar

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ActivityPickerActivity : AppCompatActivity() {
	private lateinit var recyclerView: RecyclerView
	private lateinit var searchBar: EditText
	private lateinit var progressBar: ProgressBar
	private lateinit var adapter: ActivityAdapter

	private val allGroups = mutableListOf<AppGroup>()
	private var currentSearchText = ""

	private val expandedGroups = mutableSetOf<String>()

	private val collapsedDuringSearch = mutableSetOf<String>()

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_picker)

		searchBar = findViewById(R.id.searchBar)
		progressBar = findViewById(R.id.progressBar)
		recyclerView = findViewById(R.id.recyclerView)
		recyclerView.layoutManager = LinearLayoutManager(this)

		searchBar.hint = getString(R.string.hint_search)

		adapter = ActivityAdapter(
			onActivityClick = { selected -> returnResult(selected.componentName) },
			onActivityLongClick = { selected -> showActivityDialog(selected) },
			onGroupClick = { group ->
				if (currentSearchText.isNotEmpty()) {
					if (collapsedDuringSearch.contains(group.packageName)) {
						collapsedDuringSearch.remove(group.packageName)
					} else {
						collapsedDuringSearch.add(group.packageName)
					}
				} else {
					if (expandedGroups.contains(group.packageName)) {
						expandedGroups.remove(group.packageName)
					} else {
						expandedGroups.add(group.packageName)
					}
				}
				refreshDisplayList()
			}
		)
		recyclerView.adapter = adapter

		loadActivities()

		searchBar.addTextChangedListener(object : TextWatcher {
			override fun afterTextChanged(s: Editable?) {
				currentSearchText = s.toString()
				collapsedDuringSearch.clear()
				refreshDisplayList()
			}
			override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
			override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
		})
	}

	private fun loadActivities() {
		progressBar.visibility = View.VISIBLE

		lifecycleScope.launch(Dispatchers.Default) {
			val pm = packageManager
			val packages = pm.getInstalledPackages(android.content.pm.PackageManager.GET_ACTIVITIES)

			val groups = packages.mapNotNull { pkg ->
				val appInfo = pkg.applicationInfo ?: return@mapNotNull null

				val activities = pkg.activities?.map { info ->
					ActivityItem(
						name = info.loadLabel(pm).toString().ifBlank { info.name },
						packageName = info.packageName,
						className = info.name,
						componentName = "${info.packageName}/${info.name}",
						isExported = info.exported
					)
				}?.sortedBy { it.name } ?: return@mapNotNull null

				AppGroup(
					appName = appInfo.loadLabel(pm).toString(),
					packageName = pkg.packageName,
					activities = activities,
					icon = appInfo.loadIcon(pm) ?: pm.defaultActivityIcon
				)
			}.sortedBy { it.appName }

			withContext(Dispatchers.Main) {
				allGroups.clear()
				allGroups.addAll(groups)
				refreshDisplayList()
				progressBar.visibility = View.GONE
			}
		}
	}

	private fun refreshDisplayList() {
		val flatList = mutableListOf<Any>()
		val query = currentSearchText.lowercase()
		val isSearching = query.isNotEmpty()

		for (group in allGroups) {
			val filteredActivities = if (isSearching) {
				group.activities.filter {
					it.name.lowercase().contains(query) || it.componentName.lowercase().contains(query)
				}
			} else {
				group.activities
			}

			val groupMatches = group.appName.lowercase().contains(query) ||
				group.packageName.lowercase().contains(query)

			if (!isSearching || groupMatches || filteredActivities.isNotEmpty()) {
				val showChildren = if (isSearching) {
					!collapsedDuringSearch.contains(group.packageName)
				} else {
					expandedGroups.contains(group.packageName)
				}

				group.isExpanded = showChildren

				flatList.add(group)
				if (showChildren) {
					flatList.addAll(filteredActivities)
				}
			}
		}

		adapter.updateList(flatList)

		findViewById<Button>(R.id.btnManualEntry).apply {
			visibility = if (isSearching) View.VISIBLE else View.GONE
			text = if (isSearching) {
				getString(R.string.label_use_manual, currentSearchText)
			} else {
				getString(R.string.btn_manual_entry)
			}
			setOnClickListener { returnResult(currentSearchText) }
		}
	}

	private fun showActivityDialog(item: ActivityItem) {
		val message = buildString {
			append(item.componentName)
			if (!item.isExported) {
				append("\n\n")
				append(getString(R.string.label_hidden))
			}
		}

		AlertDialog.Builder(this)
			.setTitle(item.name)
			.setMessage(message)
			.setPositiveButton(getString(R.string.dialog_use)) { _, _ -> returnResult(item.componentName) }
			.setNegativeButton(getString(R.string.dialog_cancel), null)
			.show()
	}

	private fun returnResult(component: String) {
		val data = Intent().apply { putExtra("selected_component", component) }
		setResult(RESULT_OK, data)
		finish()
	}

	data class AppGroup(
		val appName: String,
		val packageName: String,
		val activities: List<ActivityItem>,
		val icon: Drawable,
		var isExpanded: Boolean = false
	)

	data class ActivityItem(
		val name: String,
		val packageName: String,
		val className: String,
		val componentName: String,
		val isExported: Boolean
	)

	class ActivityAdapter(
		private val onActivityClick: (ActivityItem) -> Unit,
		private val onActivityLongClick: (ActivityItem) -> Unit,
		private val onGroupClick: (AppGroup) -> Unit
	) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

		private var items = listOf<Any>()

		fun updateList(newList: List<Any>) {
			items = newList
			notifyDataSetChanged()
		}

		override fun getItemViewType(position: Int) = if (items[position] is AppGroup) 0 else 1

		override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
			val inflater = LayoutInflater.from(parent.context)
			return if (viewType == 0) {
				GroupVH(inflater.inflate(R.layout.item_app_group, parent, false))
			} else {
				ActivityVH(inflater.inflate(R.layout.item_activity, parent, false))
			}
		}

		override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
			val item = items[position]
			if (holder is GroupVH && item is AppGroup) {
				holder.name.text = item.appName
				holder.sub.text = holder.itemView.context.resources
					.getQuantityString(R.plurals.activities_count, item.activities.size, item.activities.size)
				holder.icon.setImageDrawable(item.icon)

				holder.arrow.rotation = if (item.isExpanded) 180f else 0f
				holder.itemView.setOnClickListener { onGroupClick(item) }
			} else if (holder is ActivityVH && item is ActivityItem) {
				holder.name.text = "↳ ${item.name}"
				val hiddenSuffix = if (!item.isExported) {
					" ${holder.itemView.context.getString(R.string.label_hidden)}"
				} else {
					""
				}
				holder.sub.text = "${item.componentName}$hiddenSuffix"
				holder.itemView.setOnClickListener { onActivityClick(item) }
				holder.itemView.setOnLongClickListener {
					onActivityLongClick(item)
					true
				}
			}
		}

		override fun getItemCount() = items.size

		class GroupVH(v: View) : RecyclerView.ViewHolder(v) {
			val name = v.findViewById<TextView>(R.id.textAppName)
			val sub = v.findViewById<TextView>(R.id.textPkgCount)
			val icon = v.findViewById<ImageView>(R.id.imgAppIcon)
			val arrow = v.findViewById<ImageView>(R.id.imgExpandArrow)
		}

		class ActivityVH(v: View) : RecyclerView.ViewHolder(v) {
			val name = v.findViewById<TextView>(R.id.textName)
			val sub = v.findViewById<TextView>(R.id.textComponent)
		}
	}
}