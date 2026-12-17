package com.example.data.remote

import android.util.Log
import com.example.data.model.McpParamProperty
import com.example.data.model.McpToolDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class McpHandshakeResult(
    val serverName: String,
    val protocolVersion: String,
    val tools: List<McpToolDefinition>,
)

/**
 * Live HTTP JSON-RPC 2.0 client for Model Context Protocol (MCP) servers.
 * Never exposes fake or simulated tools; all discovered tools come directly from `tools/list`.
 */
class McpClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun connectAndListTools(
        serverUrl: String,
        authHeaderName: String,
        authHeaderValue: String,
    ): Result<McpHandshakeResult> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = serverUrl.trim()
            if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
                return@withContext Result.failure(IllegalArgumentException("MCP Server URL must start with https:// or http://"))
            }

            val initPayload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "initialize")
                put("params", JSONObject().apply {
                    put("protocolVersion", "2024-11-05")
                    put("capabilities", JSONObject())
                    put("clientInfo", JSONObject().apply {
                        put("name", "YOUTUBE MANAGER Android")
                        put("version", "1.0.0")
                    })
                })
            }

            val initResponse = postJsonRpc(cleanUrl, authHeaderName, authHeaderValue, initPayload)
                .getOrElse { return@withContext Result.failure(it) }

            val resultObj = initResponse.optJSONObject("result") ?: JSONObject()
            val serverInfo = resultObj.optJSONObject("serverInfo")
            val serverName = serverInfo?.optString("name").orEmpty().ifBlank { "MCP Server" }
            val protocol = resultObj.optString("protocolVersion", "2024-11-05")

            val listPayload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 2)
                put("method", "tools/list")
                put("params", JSONObject())
            }
            val listResponse = postJsonRpc(cleanUrl, authHeaderName, authHeaderValue, listPayload)
                .getOrElse { return@withContext Result.failure(it) }

            val toolsArr = listResponse.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
            val tools = (0 until toolsArr.length()).map { i ->
                val t = toolsArr.getJSONObject(i)
                val schema = t.optJSONObject("inputSchema") ?: JSONObject()
                val reqArr = schema.optJSONArray("required") ?: JSONArray()
                val requiredSet = (0 until reqArr.length()).map { reqArr.getString(it) }.toSet()
                val propsObj = schema.optJSONObject("properties") ?: JSONObject()
                val props = buildList {
                    val keys = propsObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val propDef = propsObj.optJSONObject(key) ?: JSONObject()
                        add(
                            McpParamProperty(
                                name = key,
                                type = propDef.optString("type", "string"),
                                description = propDef.optString("description", ""),
                                required = key in requiredSet,
                            )
                        )
                    }
                }
                McpToolDefinition(
                    name = t.getString("name"),
                    description = t.optString("description", "No description provided."),
                    inputSchemaJson = schema.toString(2),
                    requiredParams = requiredSet.toList(),
                    properties = props,
                )
            }

            Result.success(McpHandshakeResult(serverName, protocol, tools))
        } catch (e: Exception) {
            Log.e(TAG, "MCP connect failed", e)
            Result.failure(e)
        }
    }

    suspend fun callTool(
        serverUrl: String,
        authHeaderName: String,
        authHeaderValue: String,
        toolName: String,
        argumentsJson: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val parsedArgs = if (argumentsJson.isBlank()) JSONObject() else JSONObject(argumentsJson)
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", System.currentTimeMillis())
                put("method", "tools/call")
                put("params", JSONObject().apply {
                    put("name", toolName)
                    put("arguments", parsedArgs)
                })
            }

            val response = postJsonRpc(serverUrl.trim(), authHeaderName, authHeaderValue, payload)
                .getOrElse { return@withContext Result.failure(it) }

            val result = response.optJSONObject("result")
            if (result != null) {
                val content = result.optJSONArray("content")
                if (content != null && content.length() > 0) {
                    val textJoined = (0 until content.length()).joinToString("\n") { idx ->
                        val item = content.getJSONObject(idx)
                        item.optString("text", item.toString(2))
                    }
                    return@withContext Result.success(textJoined)
                }
                return@withContext Result.success(result.toString(2))
            }
            Result.success(response.toString(2))
        } catch (e: Exception) {
            Log.e(TAG, "MCP callTool failed", e)
            Result.failure(e)
        }
    }

    private fun postJsonRpc(
        url: String,
        authHeaderName: String,
        authHeaderValue: String,
        payload: JSONObject,
    ): Result<JSONObject> {
        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))

        if (authHeaderName.isNotBlank() && authHeaderValue.isNotBlank()) {
            builder.header(authHeaderName.trim(), authHeaderValue.trim())
        }

        client.newCall(builder.build()).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException("MCP HTTP ${res.code}: ${raw.take(240)}"))
            }
            val cleanJson = if (raw.trimStart().startsWith("data:")) {
                raw.lines()
                    .firstOrNull { it.startsWith("data:") && it.removePrefix("data:").trim().startsWith("{") }
                    ?.removePrefix("data:")?.trim()
                    ?: raw
            } else {
                raw
            }
            val json = JSONObject(cleanJson)
            val errObj = json.optJSONObject("error")
            if (errObj != null) {
                return Result.failure(
                    IllegalStateException("MCP JSON-RPC Error (${errObj.optInt("code")}): ${errObj.optString("message")}")
                )
            }
            return Result.success(json)
        }
    }

    private companion object {
        const val TAG = "McpClient"
    }
}
