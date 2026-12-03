package com.tudorEnterprises.bagofholding.interfaces

import com.tudorEnterprises.bagofholding.dataModels.responses.CreateUserResponse
import com.tudorEnterprises.bagofholding.dataModels.responses.LoginResponse
import com.tudorEnterprises.bagofholding.dataModels.requests.CreateUserRequest
import com.tudorEnterprises.bagofholding.dataModels.requests.LoginRequest
import com.tudorEnterprises.bagofholding.dataModels.responses.BaseResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface LoginService {
    @POST("api/auth/Login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/auth/Register")
    suspend fun register(@Body request: CreateUserRequest): Response<CreateUserResponse>

    @GET("api/auth/validateToken/{userId}")
    suspend fun validateToken(@Path("userId") userId: String): Response<BaseResponse>

    @DELETE("api/auth/DeleteAccount/{userId}")
    suspend fun deleteAccount(@Path("userId") userId: String): Response<BaseResponse>
}