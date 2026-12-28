package cn.mousebaoyan.mousepocket.core

/** To pick from while writing. An older phone has no picture for some, which are left out there. */
val EMOJI: Map<String, List<String>> = mapOf(
    "表情" to "😀 😄 😁 😆 😅 😂 🤣 🥹 😊 🙂 🙃 😉 😌 😍 🥰 😘 😋 😜 🤪 🤨 🧐 🤓 😎 🤩 🥳 😏 😒 😔 😟 😣 😫 🥺 😢 😭 😤 😡 🤬 🤯 😳 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤐 😶 😐 😑 😬 🙄 😮 😲 🥱 😴 🤤 😪 😵 🥴 🤢 🤮 😷 🤒 🤡 👻 💀 💩 🫠 🫡 🫣",
    "手势" to "👍 👎 👌 ✌️ 🤞 🤘 👈 👉 👆 👇 ☝️ ✋ 👋 🤙 💪 🙏 👏 🙌 🤝 ✊ 👊 🤏 🫶 👀",
    "动物" to "🐭 🐹 🐰 🐱 🐶 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🐤 🦆 🦉 🐴 🦄 🐝 🐛 🦋 🐢 🐍 🐙 🦐 🐟 🐬 🐳 🐏 🐑 🐘 🕊️",
    "食物" to "🍎 🍊 🍋 🍌 🍉 🍇 🍓 🍑 🍍 🥝 🍅 🥚 🍞 🍔 🍟 🍕 🍜 🍚 🍣 🍦 🍰 🎂 🍫 🍬 ☕ 🧋 🍺 🧊",
    "物品" to "🎉 🎁 🎈 🏆 🥇 🎓 📚 📖 📝 ✏️ 📌 📎 📅 ⏰ 💻 📱 💡 🔍 🔔 🔥 ✨ ⭐ 🌟 ⚡ 🌈 ☀️ 🌙 🌸 🌹 🍀 🚀 ✈️ 🚗 🏫 🏠 💰 🎯 🎮 🎵 ⚽ 🏀",
    "符号" to "❤️ 🧡 💛 💚 💙 💜 🖤 💔 💯 ✅ ❌ ❓ ❗ ➕ ➖ ➗ ⚠️ 🚫 ♻️ 🆗 🔴 🟢 🔵",
).mapValues { it.value.split(' ') }
