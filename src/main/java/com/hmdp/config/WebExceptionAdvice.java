package com.hmdp.config;
import com.hmdp.dto.Result;import lombok.extern.slf4j.Slf4j;import org.springframework.web.bind.annotation.*;import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;import java.util.NoSuchElementException;
@Slf4j @RestControllerAdvice
public class WebExceptionAdvice {
 @ExceptionHandler({IllegalArgumentException.class,IllegalStateException.class,NoSuchElementException.class})
 public Result handleBusiness(RuntimeException e)
   {log.warn("business rejected: {}",e.getMessage());return Result.fail(e.getMessage());}
 @ExceptionHandler(MethodArgumentTypeMismatchException.class) public Result handleType(MethodArgumentTypeMismatchException e){return Result.fail("参数类型错误: "+e.getName());}
 @ExceptionHandler(RuntimeException.class) public Result handleRuntime(RuntimeException e){log.error("unexpected server error",e);return Result.fail("服务器异常");}
}
