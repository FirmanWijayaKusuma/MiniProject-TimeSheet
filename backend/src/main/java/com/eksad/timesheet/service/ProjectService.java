package com.eksad.timesheet.service;

import com.eksad.timesheet.api.project.ProjectResponse;
import com.eksad.timesheet.api.project.SaveProjectRequest;
import com.eksad.timesheet.persistence.entity.ProjectEntity;
import com.eksad.timesheet.persistence.repository.ProjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;

    public ProjectService(ProjectRepository projectRepository) {
        this.projectRepository = projectRepository;
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listActiveProjects() {
        return projectRepository.findAllByActiveTrueOrderByNameAsc().stream()
                .map(ProjectResponse::from)
                .toList();
    }

    @Transactional
    public ProjectResponse createProject(SaveProjectRequest request) {
        String code = normalizeCode(request.code());
        ensureCodeAvailable(code);
        ProjectEntity project = projectRepository.save(new ProjectEntity(code, request.name().trim()));
        return ProjectResponse.from(project);
    }

    @Transactional
    public ProjectResponse updateProject(Long id, SaveProjectRequest request) {
        ProjectEntity project = projectRepository.findByIdAndActiveTrue(id)
                .orElseThrow(ProjectNotFoundException::new);
        String code = normalizeCode(request.code());
        if (!project.getCode().equalsIgnoreCase(code)) {
            ensureCodeAvailable(code);
        }
        project.updateDetails(code, request.name().trim());
        return ProjectResponse.from(project);
    }

    @Transactional
    public void deactivateProject(Long id) {
        ProjectEntity project = projectRepository.findById(id)
                .orElseThrow(ProjectNotFoundException::new);
        project.deactivate();
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private void ensureCodeAvailable(String code) {
        if (projectRepository.existsByCodeIgnoreCase(code)) {
            throw new DuplicateProjectCodeException();
        }
    }
}
