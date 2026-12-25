package com.scribelocal.di

import com.scribelocal.data.model.ModelRegistryImpl
import com.scribelocal.data.repository.NoteRepositoryImpl
import com.scribelocal.data.repository.TaskRepositoryImpl
import com.scribelocal.domain.repository.ModelRegistry
import com.scribelocal.domain.repository.NoteRepository
import com.scribelocal.domain.repository.TaskRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindNoteRepository(impl: NoteRepositoryImpl): NoteRepository

    @Binds
    @Singleton
    abstract fun bindTaskRepository(impl: TaskRepositoryImpl): TaskRepository

    @Binds
    @Singleton
    abstract fun bindModelRegistry(impl: ModelRegistryImpl): ModelRegistry
}
