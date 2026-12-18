package com.kaiyun.common.web;

import com.kaiyun.common.exception.BusinessException;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.Function;

/** 校验管理端上传的 Excel 文件并在处理完成后关闭输入流和工作簿。 */
public final class ExcelWorkbookReader {
    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    private ExcelWorkbookReader() { }

    public static <T> T read(MultipartFile file, Function<Workbook, T> processor) {
        if (file.isEmpty() || file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException(400, "请选择不超过 5 MB 的 Excel 文件");
        }
        try (InputStream input = new BufferedInputStream(file.getInputStream());
                Workbook workbook = WorkbookFactory.create(input)) {
            return processor.apply(workbook);
        } catch (BusinessException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new BusinessException(400, "无法读取 Excel 文件，请检查文件格式、内容或是否加密");
        }
    }
}
