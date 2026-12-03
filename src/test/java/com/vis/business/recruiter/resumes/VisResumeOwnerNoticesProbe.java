package com.vis.business.recruiter.resumes;

import java.util.List;
import java.util.Map;

import com.ccp.decorators.CcpJsonRepresentation;

/** Opens to the tests of other packages the message to the owners of the resumes of an e-mail of resumes. */
public class VisResumeOwnerNoticesProbe {

	private VisResumeOwnerNoticesProbe() {}

	public static void tellTheOwnersAboutTheSending(String email, List<CcpJsonRepresentation> rowsOfTheEmail, Map<String, String> emailHashByResumeId) {
		VisBusinessSendResumesToRecruiters.tellTheOwnersAboutTheSending(email, rowsOfTheEmail, emailHashByResumeId);
	}
}
