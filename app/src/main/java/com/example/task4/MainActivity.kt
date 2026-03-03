package com.example.task4

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import androidx.activity.compose.setContent

val jsonFormat = Json { ignoreUnknownKeys = true }

// Модели данных
@Serializable
data class Post(
    val id: Int,
    val userId: Int,
    val title: String,
    val body: String,
    val avatarUrl: String
)

@Serializable
data class Comment(
    val postId: Int,
    val id: Int,
    val name: String,
    val body: String
)

sealed class PostState {
    data class Loading(val post: Post) : PostState()
    data class Ready(val post: Post, val comments: List<Comment>) : PostState()
    data class Error(val post: Post, val message: String) : PostState()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                SocialFeedScreen()
            }
        }
    }
}

@Composable
fun SocialFeedScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val postStates = remember { mutableStateListOf<PostState>() }
    val loadingJobs = remember { mutableListOf<Job>() }

    suspend fun loadAllData() {
        loadingJobs.forEach { it.cancel() }
        loadingJobs.clear()
        postStates.clear()

        try {
            val posts = loadPosts(context)

            postStates.addAll(posts.map { PostState.Loading(it) })

            posts.forEach { post ->
                val job = scope.launch {
                    try {
                        supervisorScope {
                            val avatarDeferred = async {
                                delay(800)
                                post.avatarUrl
                            }

                            val commentsDeferred = async {
                                delay(1200)
                                loadComments(context).filter { it.postId == post.id }
                            }

                            avatarDeferred.await()
                            val comments = commentsDeferred.await()

                            val index = postStates.indexOfFirst {
                                it is PostState.Loading && it.post.id == post.id
                            }
                            if (index != -1) {
                                postStates[index] = PostState.Ready(post, comments)
                            }
                        }
                    } catch (e: CancellationException) {
                        // отмена — норм
                    } catch (e: Exception) {
                        val index = postStates.indexOfFirst {
                            it is PostState.Loading && it.post.id == post.id
                        }
                        if (index != -1) {
                            postStates[index] = PostState.Error(post, e.message ?: "Ошибка загрузки")
                        }
                    }
                }
                loadingJobs.add(job)
            }
        } catch (e: Exception) {
            postStates.add(PostState.Error(Post(0, 0, "Ошибка загрузки", "", ""), e.message ?: ""))
        }
    }

    LaunchedEffect(Unit) {
        loadAllData()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Button(
            onClick = { scope.launch { loadAllData() } },
            modifier = Modifier
                .padding(16.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            Text("Обновить")
        }

        LazyColumn {
            items(postStates) { state ->
                PostCard(state)
            }
        }
    }
}

@Composable
fun PostCard(state: PostState) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when (state) {
                is PostState.Loading -> {
                    Text(state.post.title, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(16.dp))
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    Text("Загрузка...", modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                is PostState.Ready -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = state.post.avatarUrl,
                            contentDescription = "Аватар",
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(state.post.title, style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(state.post.body)
                    Spacer(Modifier.height(12.dp))
                    Text("Комментарии (${state.comments.size})", style = MaterialTheme.typography.labelLarge)
                    state.comments.take(3).forEach { comment ->
                        Text(
                            "• ${comment.name}: ${comment.body}",
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                        )
                    }
                }
                is PostState.Error -> {
                    Text(
                        text = state.post.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        "Ошибка: ${state.message}",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

suspend fun loadPosts(context: Context): List<Post> = withContext(Dispatchers.IO) {
    val json = context.assets.open("social_posts.json").bufferedReader().readText()
    jsonFormat.decodeFromString(json)
}

suspend fun loadComments(context: Context): List<Comment> = withContext(Dispatchers.IO) {
    val json = context.assets.open("comments.json").bufferedReader().readText()
    jsonFormat.decodeFromString(json)
}