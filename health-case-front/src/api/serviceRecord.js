import request from '@/utils/request'

/**
 * 将病例表单、关联保单和附件作为 multipart 请求提交。
 * @param {FormData} formData 病例字段、可选的提交编号及 PDF 或图片附件。
 * @returns {Promise} 含保存后案件编号的接口响应。
 */
export function saveServiceRecord(formData) {
    return request.post(
        '/api/service-record/save',
        formData
    )
}

/**
 * 读取当前用户会话所属的服务记录列表。
 * @returns {Promise} 含服务记录数组的接口响应。
 */
export function getServiceRecordList() {
    return request.get(
        '/api/service-record/list'
    )
}

/**
 * 读取当前用户有权查看的案件详情及附件地址。
 * @param {number|string} id 案件编号。
 * @returns {Promise} 含案件详情的接口响应。
 */
export function getServiceRecordDetail(id) {
    return request.get(
        `/api/service-record/${id}`
    )
}
