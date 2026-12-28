package io.github.amahteru.locationspoofer.utils

import kotlinx.serialization.json.Json

/** 读取已保存的数据用：遇到不认识的字段跳过，不让整份数据读取失败。 */
val LenientJson = Json { ignoreUnknownKeys = true }
